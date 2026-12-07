#!/usr/bin/env python3
"""Audit the Android APK's bundled Box64 binary and runtime state."""

from __future__ import annotations

import argparse
import hashlib
import json
import re
import struct
import sys
import zipfile
from pathlib import Path

BOX64_PATH = "assets/runtime/payload/arm64-v8a/box64"
CHECKSUM_PATH = "assets/runtime/box64.sha256"
MANIFEST_PATH = "assets/runtime/manifest.json"
REQUIRED_COMPONENTS = {"box64", "proton-redist", "glibc-rootfs"}
REQUIRED_FILES = {
    "arm64-v8a/box64",
    "proton/proton",
}


def fail(message: str) -> None:
    raise ValueError(message)


def audit_elf(binary: bytes) -> None:
    if len(binary) < 64 or binary[:4] != b"\x7fELF":
        fail("Bundled Box64 is not a valid ELF binary")
    if binary[4] != 2:
        fail("Box64 must be ELF64")
    if binary[5] != 1:
        fail("Box64 must use little-endian ELF encoding")
    elf_type, machine = struct.unpack_from("<HH", binary, 16)
    if elf_type not in (2, 3):
        fail(f"Unexpected Box64 ELF type: {elf_type}")
    if machine != 183:
        fail(f"Box64 must target AArch64 (e_machine=183), got {machine}")


def audit_manifest(archive: zipfile.ZipFile, names: set[str]) -> str:
    if MANIFEST_PATH not in names:
        return "Proton payload not bundled (manifest absent)"
    try:
        manifest = json.loads(archive.read(MANIFEST_PATH))
    except (UnicodeDecodeError, json.JSONDecodeError) as error:
        fail(f"Runtime manifest is invalid JSON: {error}")
    if manifest.get("schemaVersion") != 1:
        fail("Unsupported runtime manifest schema")
    if manifest.get("profileId") != "proton-box64-x86_64":
        fail("Unexpected runtime profile")
    if not REQUIRED_COMPONENTS.issubset(set(manifest.get("components", []))):
        fail("Runtime manifest is missing required components")
    entries = manifest.get("files")
    if not isinstance(entries, list) or not entries:
        fail("Runtime manifest has no payload entries")
    paths = {entry.get("path") for entry in entries if isinstance(entry, dict)}
    if not REQUIRED_FILES.issubset(paths):
        fail("Runtime manifest is missing Box64 or Proton launcher")
    if not any(path.startswith("rootfs/") and path.endswith("/ld-linux-x86-64.so.2") or path == "rootfs/ld-linux-x86-64.so.2" for path in paths if isinstance(path, str)):
        fail("Runtime manifest is missing x86-64 glibc loader")
    if not any(path.startswith("rootfs/") and path.endswith("/libc.so.6") or path == "rootfs/libc.so.6" for path in paths if isinstance(path, str)):
        fail("Runtime manifest is missing x86-64 glibc libc")
    return f"Proton runtime manifest present ({len(entries)} entries)"


def audit(apk: Path) -> None:
    if not apk.is_file():
        fail(f"APK does not exist: {apk}")
    with zipfile.ZipFile(apk) as archive:
        infos = archive.infolist()
        names_list = [entry.filename for entry in infos]
        if len(names_list) != len(set(names_list)):
            fail("APK contains duplicate ZIP entries")
        names = set(names_list)
        if BOX64_PATH not in names or CHECKSUM_PATH not in names:
            fail("APK is missing bundled Box64 or its checksum sidecar")

        binary = archive.read(BOX64_PATH)
        audit_elf(binary)

        checksum_line = archive.read(CHECKSUM_PATH).decode("ascii").strip()
        match = re.fullmatch(r"([0-9a-fA-F]{64})(?:\s+.*)?", checksum_line)
        if not match:
            fail("Box64 checksum sidecar has an invalid format")
        actual = hashlib.sha256(binary).hexdigest()
        if actual != match.group(1).lower():
            fail(f"Box64 SHA-256 mismatch: expected {match.group(1)}, got {actual}")

        abis = {name.split("/")[1] for name in names if name.startswith("lib/") and len(name.split("/")) > 2}
        if "arm64-v8a" not in abis:
            fail("APK does not contain the arm64-v8a native ABI")
        runtime_state = audit_manifest(archive, names)

    print(f"APK: {apk}")
    print(f"APK bytes: {apk.stat().st_size}")
    print(f"Box64 bytes: {len(binary)}")
    print(f"Box64 SHA-256: {actual}")
    print(f"Native ABIs: {', '.join(sorted(abis))}")
    print(f"Runtime: {runtime_state}")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path)
    args = parser.parse_args()
    try:
        audit(args.apk)
    except (OSError, zipfile.BadZipFile, UnicodeDecodeError, ValueError) as error:
        print(f"APK audit failed: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
