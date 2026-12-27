#!/usr/bin/env python3
import tempfile
import unittest
from pathlib import Path
from assemble_trial_rootfs import copy_file, find_library, root_path


class TrialAssembly(unittest.TestCase):
    def test_absolute_alias_is_inside_root(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / "lib").mkdir()
            (root / "usr/lib").mkdir(parents=True)
            (root / "usr/lib/libtest.so.1").write_text("target")
            (root / "lib/libtest.so.1").symlink_to("/usr/lib/libtest.so.1")
            self.assertEqual(find_library(root, "libtest.so.1"), root / "usr/lib/libtest.so.1")

    def test_copy_replaces_alias_not_referent(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / "bin").mkdir()
            (root / "sbin").mkdir()
            busybox = root / "bin/busybox"
            busybox.write_text("original")
            (root / "sbin/losetup").symlink_to("../bin/busybox")
            source = root / "fixture"
            source.write_text("helper")
            copied = copy_file(source, root, "sbin/losetup", 0o755)
            self.assertEqual(copied.read_text(), "helper")
            self.assertFalse(copied.is_symlink())
            self.assertEqual(busybox.read_text(), "original")

    def test_redirected_parent_rejected_before_mkdir(self):
        with tempfile.TemporaryDirectory() as temp:
            parent = Path(temp)
            root = parent / "root"
            outside = parent / "outside"
            root.mkdir()
            outside.mkdir()
            (root / "redir").symlink_to(str(outside))
            source = root / "fixture"
            source.write_text("helper")
            with self.assertRaises(ValueError):
                copy_file(source, root, "redir/new/file", 0o755)
            self.assertFalse((outside / "new").exists())

    def test_escape_and_loop_rejected(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / "escape").symlink_to("../not-in-root")
            (root / "loop").symlink_to("loop")
            for name in ("escape", "loop"):
                with self.assertRaises(ValueError):
                    root_path(root, name)


if __name__ == "__main__":
    unittest.main()
