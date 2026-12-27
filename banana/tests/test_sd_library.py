"""SD directory-handle storage fixtures (regular temp dir, no actual SD mount)."""
import os
import json
import tempfile
import unittest
from pathlib import Path
from session import Session
from library_store import SdLibraryStore
KEY="qaAlbum0001"
class SdLibraryData(unittest.TestCase):
    def store(self, directory):
        # Exercise the storage layer without bypassing any real mount guard.
        obj=SdLibraryStore.__new__(SdLibraryStore)
        obj.dirfd=os.open(directory,os.O_RDONLY|os.O_DIRECTORY|os.O_CLOEXEC)
        obj.last=None
        self.addCleanup(obj.close)
        return obj
    def test_roundtrip_and_atomic_invalid(self):
        with tempfile.TemporaryDirectory() as d:
            s=Session();s.action("tab","music")
            s.action("load",{"url":KEY,"title":"Fixture","kind":"music"})
            s.action("album_add",{"name":"Album","id":KEY})
            a=self.store(d);a.save(s)
            b=self.store(d);fresh=Session();b.load(fresh)
            self.assertEqual(fresh.library(),s.library())
            path=Path(d)/"library.json"
            damaged=json.loads(path.read_text())
            damaged["saved"]=["invalid"]
            path.write_text(json.dumps(damaged))
            unchanged=fresh.library()
            with self.assertRaises(ValueError):b.load(fresh)
            self.assertEqual(fresh.library(),unchanged)
            self.assertEqual(json.loads(path.read_text()),damaged)
    def test_missing_and_symlink_not_followed(self):
        with tempfile.TemporaryDirectory() as d:
            a=self.store(d);s=Session();a.load(s)
            path=Path(d)/"outside";path.write_text("unchanged")
            (Path(d)/"library.json").symlink_to(path)
            with self.assertRaises(OSError):a.load(s)
            self.assertEqual(path.read_text(),"unchanged")
if __name__=="__main__":
    unittest.main()
