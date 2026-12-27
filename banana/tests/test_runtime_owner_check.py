"""Pure verity table parsing fixtures, no device access/mount."""
import sys
import unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "rgds"))
from runtime_owner_check import decode_verity_table
TABLE = "0 336 verity 1 7:1 7:2 4096 4096 42 0 sha256 " + "a"*64 + " " + "b"*64
class RuntimeOwnerCheck(unittest.TestCase):
    def test_exact(self):
        result=decode_verity_table(TABLE,42)
        self.assertEqual(result["root_hash"],"a"*64)
        self.assertEqual(result["data_blocks"],42)
        self.assertEqual(decode_verity_table(TABLE+" 0",42),result)

    def test_refuse_weakened_or_wrong_mapping(self):
        for value in (TABLE+" 1 ignore_corruption", TABLE+" 1 check_at_most_once",
                      TABLE.replace("336","335"), TABLE.replace("7:2","7:1"),
                      TABLE.replace("42 0","42 1"), TABLE.replace("verity","linear"),
                      TABLE+"\n"+TABLE, TABLE.replace("verity 1","verity 0")):
            with self.subTest(value=value), self.assertRaises(ValueError):
                decode_verity_table(value,42)

    def test_bad_count(self):
        for count in (0,43,"42",True):
            with self.subTest(count=count), self.assertRaises(ValueError):
                decode_verity_table(TABLE,count)
if __name__=="__main__":
    unittest.main()
