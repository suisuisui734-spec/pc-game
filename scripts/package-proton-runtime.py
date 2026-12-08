#!/usr/bin/env python3
"""Assemble a verified Proton + x86-64 glibc payload for the Android APK."""

from __future__ import annotations

import argparse
import importlib.util
import os
import shutil
import stat
import struct
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MANIFEST_SCRIPT = ROOT / "scripts" / "generate-runtime-manifest.py"
DEFAULT_PAYLOAD = ROOT / "app/src/main/assets/runtime/payload"
DEFAULT_MANIFEST = ROOT / "app/src/main/assets/runtime/manifest.json"


def require_elf(path: Path, machine: int, label: str) -> None:
    resolved = path.resolve(strict=True)
    with resolved.open("rb") as stream:
        header = stream.read(64)
    if len(header) < 64 or header[:4] != b"\x7fELF" or header[4] != 2 or header[5] != 1:
        raise ValueError(f"{label} must be a little-endian ELF64 file: {path}")
    actual = struct.unpack_from("<H", header, 18)[0]
    if actual != machine:
        raise ValueError(f"{label} has ELF machine {actual}, expected {machine}: {path}")


def find_file(root: Path, candidates: tuple[str, ...], label: str) -> Path:
    for candidate in candidates:
        path = root / candidate
        if path.is_file():
            return path
    raise ValueError(f"Missing {label}; checked: {', '.join(candidates)}")


def validate_inputs(proton: Path, rootfs: Path, box64: Path) -> tuple[Path, Path, Path]:
    proton = proton.resolve(strict=True)
    rootfs = rootfs.resolve(strict=True)
    box64 = box64.resolve(strict=True)
    if not proton.is_dir() or not rootfs.is_dir():
        raise ValueError("Proton redistributable and glibc rootfs must be directories")
    launcher = proton / "proton"
    if not launcher.is_file() or not os.access(launcher, os.X_OK):
        raise ValueError("Proton redistributable must contain an executable proton launcher")
    python = find_file(rootfs, ("usr/bin/python3", "usr/bin/python3.11", "usr/bin/python3.10", "bin/python3"), "x86-64 Python 3")
    loader = find_file(rootfs, ("lib64/ld-linux-x86-64.so.2", "lib/x86_64-linux-gnu/ld-linux-x86-64.so.2", "usr/lib64/ld-linux-x86-64.so.2"), "x86-64 glibc loader")
    libc = find_file(rootfs, ("lib/x86_64-linux-gnu/libc.so.6", "usr/lib/x86_64-linux-gnu/libc.so.6", "usr/lib64/libc.so.6"), "x86-64 glibc")
    if not os.access(python, os.X_OK):
        raise ValueError("Python 3 in rootfs is not executable")
    require_elf(python, 62, "Python 3")
    require_elf(loader, 62, "glibc loader")
    require_elf(libc, 62, "glibc libc")
    require_elf(box64, 183, "Box64")
    return proton, rootfs, box64


def assemble(proton: Path, rootfs: Path, box64: Path, payload: Path, manifest: Path, version: str) -> None:
    proton, rootfs, box64 = validate_inputs(proton, rootfs, box64)
    payload = payload.resolve()
    manifest = manifest.resolve()
    if not version.strip() or len(version) > 96:
        raise ValueError("Runtime version must contain 1..96 characters")
    if payload == rootfs or payload == proton or payload == box64:
        raise ValueError("Payload destination cannot overwrite an input")

    payload.parent.mkdir(parents=True, exist_ok=True)
    manifest.parent.mkdir(parents=True, exist_ok=True)
    staging = Path(tempfile.mkdtemp(prefix=".pcgame-payload-", dir=payload.parent))
    backup = payload.with_name(payload.name + ".previous")
    manifest_backup = manifest.with_name(manifest.name + ".previous")
    try:
        box64_destination = staging / "arm64-v8a" / "box64"\n        box64_destination.parent.mkdir(parents=True, exist_ok=True)\n        shutil.copy2(box64, box64_destination, follow_symlinks=True)
        (staging / "arm64-v8a" / "box64").chmod(
            (staging / "arm64-v8a" / "box64").stat().st_mode | stat.S_IXUSR | stat.S_IXGRP | stat.S_IXOTH
        )
        shutil.copytree(proton, staging / "proton", symlinks=True)
        shutil.copytree(rootfs, staging / "rootfs", symlinks=True)

        generator_output = staging.parent / (staging.name + "-manifest.json")
        subprocess.run(
            [sys.executable, str(MANIFEST_SCRIPT), "--payload", str(staging),
             "--output", str(generator_output), "--version", version],
            check=True,
        )

        if backup.exists():
            shutil.rmtree(backup)
        if manifest_backup.exists():
            manifest_backup.unlink()
        if payload.exists():
            payload.rename(backup)
        if manifest.exists():
            manifest.rename(manifest_backup)
        try:
            staging.rename(payload)
            generator_output.replace(manifest)
        except Exception:
            if payload.exists():
                shutil.rmtree(payload)
            if backup.exists():
                backup.rename(payload)
            if manifest.exists():
                manifest.unlink()
            if manifest_backup.exists():
                manifest_backup.rename(manifest)
            raise
        if backup.exists():
            shutil.rmtree(backup)
        if manifest_backup.exists():
            manifest_backup.unlink()
        print(f"Runtime payload assembled: {payload}")
        print(f"Runtime manifest generated: {manifest}")
    finally:
        if staging.exists():
            shutil.rmtree(staging)
        temporary_manifest = staging.parent / (staging.name + "-manifest.json")
        if temporary_manifest.exists():
            temporary_manifest.unlink()


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--proton", type=Path, required=True, help="Root of the official Proton redist")
    parser.add_argument("--rootfs", type=Path, required=True, help="Prepared x86-64 glibc root filesystem")
    parser.add_argument("--box64", type=Path, default=DEFAULT_PAYLOAD / "arm64-v8a/box64")
    parser.add_argument("--payload", type=Path, default=DEFAULT_PAYLOAD)
    parser.add_argument("--manifest", type=Path, default=DEFAULT_MANIFEST)
    parser.add_argument("--version", required=True, help="Pinned runtime version identifier")
    args = parser.parse_args()
    try:
        assemble(args.proton, args.rootfs, args.box64, args.payload, args.manifest, args.version)
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        print(f"Runtime packaging failed: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
