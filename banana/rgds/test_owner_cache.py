#!/usr/bin/env python3
'''Exercise the shipped wrapper in a disposable host directory, no device.'''
import os
import pathlib
import subprocess
import tempfile
import unittest

SOURCE = pathlib.Path(__file__).with_name('tube-standalone-app.sh').read_text()


@unittest.skipUnless(os.geteuid() == 0, 'fixture needs root-owned private directory')
class CacheTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(prefix='tube-owner-cache-fixture-')
        self.addCleanup(self.tmp.cleanup)
        self.root = pathlib.Path(self.tmp.name)
        self.parent = self.root / 'banana'
        self.parent.mkdir(mode=0o755)
        (self.parent / 'tube-runtime-qualified').write_text('fixture')
        self.cache = self.parent / 'tube-owner-cache'
        self.owner = self.root / 'owner'
        self.owner.write_text('#!/bin/sh\nset -eu\ntest "$HOME" = "$XDG_CACHE_HOME" && test "$HOME" = "$MESA_SHADER_CACHE_DIR"\ntest "$MESA_SHADER_CACHE_MAX_SIZE" = 8M\ntest -z "${UNTRUSTED_CACHE_TEST:-}"\nprintf "cache-ok" > "$HOME/probe"\n')
        self.owner.chmod(0o755)
        self.wrapper = self.root / 'app.sh'
        self.wrapper.write_text(SOURCE.replace('/run/banana', str(self.parent)).replace('/usr/libexec/banana/tube/standalone-owner', str(self.owner)))

    def launch(self):
        return subprocess.run(['sh', str(self.wrapper)], env=dict(os.environ, UNTRUSTED_CACHE_TEST='ignored'), text=True, capture_output=True)

    def test_create_and_reuse(self):
        self.assertEqual(self.launch().returncode, 0)
        self.assertEqual((self.cache / 'probe').read_text(), 'cache-ok')
        self.assertEqual(self.cache.stat().st_mode & 0o777, 0o700)
        self.assertEqual(self.launch().returncode, 0)

    def test_unsafe_parent(self):
        self.parent.chmod(0o777)
        self.assertNotEqual(self.launch().returncode, 0)
        self.assertFalse(self.cache.exists())

    def test_symlink_cache(self):
        target = self.root / 'unrelated'
        target.mkdir(mode=0o700)
        self.cache.symlink_to(target)
        self.assertNotEqual(self.launch().returncode, 0)
        self.assertFalse((target / 'probe').exists())

    def test_world_writable_cache(self):
        self.cache.mkdir()
        self.cache.chmod(0o777)
        self.assertNotEqual(self.launch().returncode, 0)
        self.assertFalse((self.cache / 'probe').exists())

    def test_unqualified_runtime(self):
        # An independent wrapper points at a nonexistent receipt.
        self.wrapper.write_text(self.wrapper.read_text().replace('tube-runtime-qualified', 'missing-receipt'))
        self.assertNotEqual(self.launch().returncode, 0)
        self.assertFalse(self.cache.exists())


if __name__ == '__main__':
    unittest.main()
