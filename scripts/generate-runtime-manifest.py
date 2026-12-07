#!/usr/bin/env python3
"""Generate the deterministic manifest consumed by RuntimeBootstrap."""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import posixpath
import stat
import tempfile
from pathlib import Path
from typing import Any

PROFILE_ID = "proton-box64-x86_64"
REQUIRED_COMPONENTS = ["box64", "proton-redist", "glibc-rootfs"]


def sha256_file(path: Path) -> tuple[int, str]:
    digest = hashlib.sha256()
    size = 0
    with path.open("rb") as stream:
        while chunk := stream.read(1024 * 1024):
            size += len(chunk)
            digest.update(chunk)
    return size, digest.hexdigest()


def is_inside(path: Path, root: Path) -> bool:
    try:
        path.relative_to(root)
        return True
    except ValueError:
        return False


def resolve_virtual_root(root: Path, relative: str) -> Path:
    namespace = relative.split("/", 1)[0]
    pending = relative.split("/")
    resolved: list[str] = []
    visited: set[str] = set()
    hops = 0

    while pending:
        part = pending.pop(0)
        if part in ("", "."):
            continue
        if part == "..":
            if not resolved or "/".join(resolved) == namespace:
                raise ValueError("Symlink target escapes component root")
            resolved.pop()
            continue

        candidate_parts = resolved + [part]
        candidate_relative = "/".join(candidate_parts)
        candidate = root.joinpath(*candidate_parts)

        if candidate.is_symlink():
            hops += 1
            if hops > 40 or candidate_relative in visited:
                raise ValueError(f"Symlink cycle detected: {candidate_relative}")
            visited.add(candidate_relative)
            raw_target = os.readlink(candidate)
            if raw_target.startswith("/"):
                target_relative = posixpath.normpath(
                    posixpath.join(namespace, raw_target.lstrip("/"))
                )
            else:
                target_relative = posixpath.normpath(
                    posixpath.join(posixpath.dirname(candidate_relative), raw_target)
                )
            if target_relative != namespace and not target_relative.startswith(namespace + "/"):
                raise ValueError(f"Symlink escapes component root: {candidate_relative}")
            resolved = []
            pending = target_relative.split("/") + pending
        else:
            if pending and not candidate.is_dir():
                raise ValueError(f"Symlink target parent is not a directory: {candidate_relative}")
            resolved.append(part)

    result = root.joinpath(*resolved)
    if not os.path.lexists(result):
        raise ValueError(f"Symlink target does not exist: {relative}")
    return result

def safe_symlink_target(root: Path, link_relative: str, raw_target: str) -> str:
    if not raw_target or "\\\\" in raw_target:
        raise ValueError(f"Invalid symlink target for {link_relative}: {raw_target!r}")

    # Absolute Linux links are interpreted relative to their bundled component root,
    # then rewritten to relative links so they cannot escape Android storage.
    namespace = link_relative.split("/", 1)[0]
    if raw_target.startswith("/"):
        target_from_root = posixpath.normpath(posixpath.join(namespace, raw_target.lstrip("/")))
    else:
        target_from_root = posixpath.normpath(
            posixpath.join(posixpath.dirname(link_relative), raw_target)
        )

    if target_from_root != namespace and not target_from_root.startswith(namespace + "/"):
        raise ValueError(f"Symlink escapes component root: {link_relative} -> {raw_target}")

    resolve_virtual_root(root, target_from_root)
    link_parent = posixpath.dirname(link_relative) or "."
    return posixpath.relpath(target_from_root, link_parent)

def collect_payload(root: Path) -> list[dict[str, Any]]:
    entries: list[dict[str, Any]] = []
    resolved_root = root.resolve(strict=True)

    def visit(directory: Path, relative_directory: str = "") -> None:
        with os.scandir(directory) as iterator:
            children = sorted(iterator, key=lambda item: item.name)

        for child in children:
            relative = posixpath.join(relative_directory, child.name) if relative_directory else child.name
            path = directory / child.name

            if child.is_symlink():
                target = safe_symlink_target(resolved_root, relative, os.readlink(path))
                entries.append({"path": relative, "type": "symlink", "target": target})
            elif child.is_dir(follow_symlinks=False):
                visit(path, relative)
            elif child.is_file(follow_symlinks=False):
                mode = path.stat(follow_symlinks=False).st_mode
                if not stat.S_ISREG(mode):
                    raise ValueError(f"Unsupported payload file type: {relative}")
                size, digest = sha256_file(path)
                entries.append({
                    "path": relative,
                    "type": "file",
                    "size": size,
                    "sha256": digest,
                    "executable": bool(mode & 0o111),
                })
            else:
                raise ValueError(f"Unsupported filesystem entry: {relative}")

    visit(resolved_root)
    entries.sort(key=lambda entry: entry["path"])
    return entries


def validate_required_entries(entries: list[dict[str, Any]]) -> None:
    by_path = {entry["path"]: entry for entry in entries}
    for required in ("arm64-v8a/box64", "proton/proton"):
        if required not in by_path or by_path[required]["type"] != "file":
            raise ValueError(f"Required regular file is missing: {required}")
        if not by_path[required]["executable"]:
            raise ValueError(f"Required executable bit is missing: {required}")

    for basename in ("ld-linux-x86-64.so.2", "libc.so.6"):
        if not any(
            entry["path"].startswith("rootfs/")
            and posixpath.basename(entry["path"]) == basename
            for entry in entries
        ):
            raise ValueError(f"Required x86-64 glibc entry is missing: {basename}")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--payload", type=Path, default=Path("app/src/main/assets/runtime/payload"))
    parser.add_argument("--output", type=Path, default=Path("app/src/main/assets/runtime/manifest.json"))
    parser.add_argument("--version", required=True)
    args = parser.parse_args()

    root = args.payload.resolve(strict=True)
    if not root.is_dir():
        raise ValueError(f"Payload root is not a directory: {root}")

    entries = collect_payload(root)
    validate_required_entries(entries)
    manifest = {
        "schemaVersion": 1,
        "version": args.version,
        "profileId": PROFILE_ID,
        "components": REQUIRED_COMPONENTS,
        "files": entries,
    }

    args.output.parent.mkdir(parents=True, exist_ok=True)
    fd, temporary_name = tempfile.mkstemp(prefix=args.output.name + ".", dir=args.output.parent)
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as stream:
            json.dump(manifest, stream, indent=2, sort_keys=False)
            stream.write("\n")
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(temporary_name, args.output)
    except Exception:
        try:
            os.unlink(temporary_name)
        except FileNotFoundError:
            pass
        raise

    regular_files = sum(entry["type"] == "file" for entry in entries)
    symlinks = len(entries) - regular_files
    total_bytes = sum(entry.get("size", 0) for entry in entries)
    print(f"Manifest: {args.output}")
    print(f"Entries: {len(entries)} ({regular_files} files, {symlinks} symlinks)")
    print(f"Payload bytes: {total_bytes}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
