import tempfile, unittest
from pathlib import Path
from unittest.mock import patch
from qualify_runtime_closure import closure, ROOT_DIRS, HELPERS, resolved

class ClosureTests(unittest.TestCase):
    def test_graph_and_system_abi(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d)/"target";root.mkdir()
            for n in ROOT_DIRS:(root/n).mkdir(parents=True,exist_ok=True)
            for n in HELPERS:
                f=root/n;f.parent.mkdir(parents=True,exist_ok=True);f.write_bytes(b"\x7fELF")
            lib=root/"usr/lib/libtest.so.1";lib.write_bytes(b"\x7fELF")
            (root/"usr/lib/libtest.so").symlink_to("libtest.so.1")
            host=Path(d)/"app";host.write_bytes(b"\x7fELF")
            def info(p):
                return (["libtest.so","libc.so.6","libmissing.so.1"] if p==host else [],[])
            with patch("qualify_runtime_closure.info",side_effect=info):
                report=closure(root,host)
            self.assertIn("usr/lib/libtest.so",report["entries"])
            self.assertIn("libc.so.6",report["device_system_abi"])
            self.assertIn("libmissing.so.1",report["unresolved"])
            self.assertFalse(report["distribution_ready"])
    def test_symlink_bounds(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d);(root/"lib").mkdir();(root/"lib/real").write_bytes(b"data")
            (root/"lib/alias").symlink_to("/lib/real")
            self.assertEqual(resolved(root,Path("lib/alias")),root/"lib/real")
            (root/"lib/escape").symlink_to("../../etc/passwd")
            with self.assertRaises(ValueError):resolved(root,Path("lib/escape"))
if __name__=="__main__":unittest.main()
