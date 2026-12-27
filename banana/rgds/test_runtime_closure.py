import tempfile, unittest
from pathlib import Path
from unittest.mock import patch
from qualify_runtime_closure import closure, ROOT_DIRS, HELPERS, resolved
from stage_runtime import destination, clean_rpath
from qualify_image import inventory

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
    def test_stage_paths(self):
        target=Path("/work/metadata/runtime/target")
        self.assertEqual(destination("usr/lib/gstreamer-1.0/libgstqa.so"),Path("runtime/lib/gstreamer-1.0/libgstqa.so"))
        self.assertEqual(destination("lib/libmount.so.1"),Path("runtime/lib/libmount.so.1"))
        self.assertEqual(clean_rpath(["/work/metadata/runtime/host/aarch64-buildroot-linux-gnu/sysroot/usr/lib:/work/metadata/runtime/build/lib/.libs:$ORIGIN"],target),["$ORIGIN"])
        with self.assertRaises(ValueError):clean_rpath(["/unknown/lib"],target)
        with self.assertRaises(ValueError):destination("etc/passwd")
    def test_image_manifest(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d);(root/"bin").mkdir();p=root/"bin/tool";p.write_bytes(b"QA")
            (root/"bin/alias").symlink_to("tool")
            report=inventory(root);self.assertEqual(report["aliases"],{"bin/alias":"tool"})
            self.assertEqual(report["files"]["bin/tool"]["bytes"],2)
            p.chmod(0o4755)
            with self.assertRaises(ValueError):inventory(root)
    def test_symlink_bounds(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d);(root/"lib").mkdir();(root/"lib/real").write_bytes(b"data")
            (root/"lib/alias").symlink_to("/lib/real")
            self.assertEqual(resolved(root,Path("lib/alias")),root/"lib/real")
            (root/"lib/escape").symlink_to("../../etc/passwd")
            with self.assertRaises(ValueError):resolved(root,Path("lib/escape"))
if __name__=="__main__":unittest.main()
