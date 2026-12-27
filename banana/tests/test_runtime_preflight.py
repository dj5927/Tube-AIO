"""Offline synthetic observation fixtures; no mounts/device access."""
import sys
import unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "rgds"))
from runtime_preflight import verify, parse_mountinfo

PIN = dict(root_hash="a"*64, salt="b"*64, format=1, algorithm="sha256",
           data_block_size=4096, hash_block_size=4096, superblock=False, data_blocks=42)
OBS = dict(PIN, mapping_readonly=True, verity_target=True, mount_id=83, device="254:0")
BASE = "83 22 254:0 / /run/banana/tube-runtime ro,nosuid,nodev - squashfs /dev/dm-0 ro\n"

class PreflightTest(unittest.TestCase):
    def test_match(self):
        self.assertEqual(verify(BASE, PIN, OBS), (83, "254:0"))

    def test_wrong_mapping(self):
        changes = (dict(verity_target=False),dict(mapping_readonly=False),
                   dict(root_hash="c"*64),dict(salt="c"*64),dict(data_blocks=43),
                   dict(mount_id=84),dict(device="7:0"))
        for change in changes:
            with self.subTest(change=change), self.assertRaises(ValueError):
                verify(BASE, PIN, dict(OBS, **change))

    def test_bad_pin(self):
        for change in (dict(root_hash=""),dict(data_blocks=0),dict(format=2)):
            with self.subTest(change=change), self.assertRaises(ValueError):
                verify(BASE, dict(PIN, **change), OBS)

    def test_mount_restrictions(self):
        for text in (BASE.replace("ro,nosuid,nodev","ro,nodev"),
                     BASE.replace("ro,nosuid,nodev","rw,nosuid,nodev"),
                     BASE.replace("nodev","nodev,noexec"), BASE.replace("dm-0 ro","dm-0 rw"),
                     BASE.replace("squashfs","ext4"), BASE.replace("254:0 / ","254:0 /sub ")):
            with self.subTest(text=text), self.assertRaises(ValueError):
                verify(text, PIN, OBS)

    def test_stacked_nested_missing(self):
        for text in ("",BASE+BASE.replace("83 22","84 22"),
                     BASE+BASE.replace("83 22","84 83").replace("tube-runtime ","tube-runtime/app ")):
            with self.subTest(text=text), self.assertRaises(ValueError):
                verify(text, PIN, OBS)

    def test_escapes_and_duplicate(self):
        self.assertEqual(parse_mountinfo(BASE.replace("tube-runtime",r"tube\040runtime"))[0][3],
                         "/run/banana/tube runtime")
        with self.assertRaises(ValueError):
            parse_mountinfo(BASE+BASE)
if __name__ == "__main__":
    unittest.main()
