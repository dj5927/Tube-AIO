"""Offline table and receipt validation, no root or device actions."""
import sys
import unittest
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/"rgds"))
from runtime_mount import build_table
PIN=dict(format=1,algorithm="sha256",data_block_size=4096,hash_block_size=4096,
         data_blocks=42,superblock=False,root_hash="a"*64,salt="b"*64,
         image={"bytes":42*4096},tree={"bytes":4096})
class RuntimeMountPlan(unittest.TestCase):
    def test_exact_table(self):
        self.assertEqual(build_table(PIN,"7:0","7:1"),
                         "0 336 verity 1 7:0 7:1 4096 4096 42 0 sha256 "+"a"*64+" "+"b"*64)
    def test_invalid(self):
        for change in (dict(root_hash="bad"),dict(data_blocks=43),dict(tree={"bytes":1}),
                       dict(image={"bytes":0}),dict(algorithm="sha1")):
            with self.subTest(change=change),self.assertRaises(ValueError):
                build_table(dict(PIN,**change),"7:0","7:1")
        for devices in (("7:0","7:0"),("bad","7:1")):
            with self.assertRaises(ValueError):build_table(PIN,*devices)
if __name__=="__main__":
    unittest.main()
