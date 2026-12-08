from __future__ import annotations

import importlib.util
import struct
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parents[1] / "scripts" / "package-proton-runtime.py"
SPEC = importlib.util.spec_from_file_location("package_proton_runtime", SCRIPT)
if SPEC is None or SPEC.loader is None:
    raise ImportError(f"Cannot load runtime packager: {SCRIPT}")
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


def fake_elf(machine: int) -> bytes:
    header = bytearray(64)
    header[:4] = b"\x7fELF"
    header[4] = 2
    header[5] = 1
    struct.pack_into("<H", header, 18, machine)
    return bytes(header)


class RuntimePackagerTests(unittest.TestCase):
    def setUp(self) -> None:
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.proton = self.root / "proton"
        self.rootfs = self.root / "rootfs"
        self.box64 = self.root / "box64"
        self.proton.mkdir()
        (self.proton / "proton").write_text("#!/bin/sh\nexit 0\n", encoding="utf-8")
        (self.proton / "proton").chmod(0o755)
        (self.rootfs / "usr/bin").mkdir(parents=True)
        (self.rootfs / "lib64").mkdir(parents=True)
        (self.rootfs / "lib/x86_64-linux-gnu").mkdir(parents=True)
        (self.rootfs / "usr/bin/python3").write_bytes(fake_elf(62))
        (self.rootfs / "usr/bin/python3").chmod(0o755)
        (self.rootfs / "lib64/ld-linux-x86-64.so.2").write_bytes(fake_elf(62))
        (self.rootfs / "lib/x86_64-linux-gnu/libc.so.6").write_bytes(fake_elf(62))
        self.box64.write_bytes(fake_elf(183))
        self.payload = self.root / "assets/runtime/payload"
        self.manifest = self.root / "assets/runtime/manifest.json"

    def tearDown(self) -> None:
        self.temp.cleanup()

    def test_validates_architectures_and_required_runtime_files(self) -> None:
        MODULE.validate_inputs(self.proton, self.rootfs, self.box64)

    def test_rejects_arm64_python_in_x86_64_rootfs(self) -> None:
        (self.rootfs / "usr/bin/python3").write_bytes(fake_elf(183))
        with self.assertRaisesRegex(ValueError, "Python 3 has ELF machine"):
            MODULE.validate_inputs(self.proton, self.rootfs, self.box64)

    def test_assembles_payload_and_manifest(self) -> None:
        MODULE.assemble(
            self.proton, self.rootfs, self.box64,
            self.payload, self.manifest, "proton-11.0-3+glibc-test"
        )
        self.assertTrue((self.payload / "arm64-v8a/box64").is_file())
        self.assertTrue((self.payload / "proton/proton").is_file())
        self.assertTrue((self.payload / "rootfs/usr/bin/python3").is_file())
        self.assertTrue(self.manifest.is_file())


if __name__ == "__main__":
    unittest.main()
