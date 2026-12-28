#!/usr/bin/env python3
"""Regression for a 077 build umask leaking into the app runtime image."""
import os
import pathlib
import stat
import tempfile
import unittest
from qualify_image import inventory, normalize_runtime_permissions

class RuntimePermissionsTest(unittest.TestCase):
    def test_private_staging_is_normalized(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=pathlib.Path(tmp)/'runtime'
            old=os.umask(0o077)
            try:
                root.mkdir()
                (root/'app').mkdir()
                (root/'app/preview.py').write_text('print("ready")')
                exe=root/'app/worker';exe.write_bytes(b'fixture');exe.chmod(0o700)
                (root/'alias').symlink_to('app/worker')
            finally:os.umask(old)
            with self.assertRaisesRegex(ValueError,'directory mode'):
                inventory(root)
            normalize_runtime_permissions(root)
            result=inventory(root)
            self.assertEqual(result['directories']['.'],0o755)
            self.assertEqual(result['directories']['app'],0o755)
            self.assertEqual(result['files']['app/preview.py']['mode'],0o644)
            self.assertEqual(result['files']['app/worker']['mode'],0o755)
            self.assertEqual(result['aliases'],{'alias':'app/worker'})
            self.assertEqual((root/'app/worker').read_bytes(),b'fixture')

    def test_forbid_privileged_file(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=pathlib.Path(tmp)
            item=root/'setuid';item.write_bytes(b'fixture');item.chmod(0o4755)
            with self.assertRaisesRegex(ValueError,'privileged file'):
                normalize_runtime_permissions(root)

    def test_invalid_alias_stays_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=pathlib.Path(tmp)/'runtime';root.mkdir()
            (root/'alias').symlink_to('/etc/passwd')
            normalize_runtime_permissions(root)
            with self.assertRaisesRegex(ValueError,'alias escapes'):
                inventory(root)

if __name__=='__main__':unittest.main()
