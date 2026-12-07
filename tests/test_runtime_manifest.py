from __future__ import annotations

import importlib.util
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parents[1] / "scripts" / "generate-runtime-manifest.py"
SPEC = importlib.util.spec_from_file_location("generate_runtime_manifest", SCRIPT)
if SPEC is None or SPEC.loader is None:
    raise ImportError(f"Cannot load manifest generator: {SCRIPT}")
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)
safe_symlink_target = MODULE.safe_symlink_target


class SymlinkManifestTests(unittest.TestCase):
    def setUp(self) -> None:
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        (self.root / "rootfs/lib").mkdir(parents=True)
        (self.root / "rootfs/lib64").mkdir(parents=True)
        (self.root / "rootfs/lib64/libc.so.6").write_bytes(b"glibc")

    def tearDown(self) -> None:
        self.temp.cleanup()

    def test_normalizes_absolute_linux_target_inside_component(self) -> None:
        target = safe_symlink_target(self.root, "rootfs/lib/libc.so.6", "/lib64/libc.so.6")
        self.assertEqual(target, "../lib64/libc.so.6")

    def test_preserves_safe_relative_target(self) -> None:
        target = safe_symlink_target(self.root, "rootfs/lib/libc.so.6", "../lib64/libc.so.6")
        self.assertEqual(target, "../lib64/libc.so.6")

    def test_rejects_windows_backslash_target(self) -> None:
        with self.assertRaises(ValueError):
            safe_symlink_target(self.root, "rootfs/lib/link", r"..\\outside")

    def test_rejects_escape_from_component_root(self) -> None:
        with self.assertRaises(ValueError):
            safe_symlink_target(self.root, "rootfs/lib/link", "../../outside")

    def test_rejects_symlink_cycle(self) -> None:
        (self.root / "rootfs/lib/a").symlink_to("b")
        (self.root / "rootfs/lib/b").symlink_to("a")
        with self.assertRaises(ValueError):
            safe_symlink_target(self.root, "rootfs/lib/link", "a")


if __name__ == "__main__":
    unittest.main()
