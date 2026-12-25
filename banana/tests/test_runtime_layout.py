"""Source-only layout checker; synthetic paths are not actual WPE output."""
import importlib.util, os, tempfile, unittest
from pathlib import Path
FILE=Path(__file__).resolve().parents[1]/'rgds/verify_wpe_layout.py'
spec=importlib.util.spec_from_file_location('verify_wpe_layout',FILE)
module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
class RuntimeLayoutTest(unittest.TestCase):
    def test_requires_exact_cache_and_real_helpers(self):
        with tempfile.TemporaryDirectory() as d:
            target=Path(d)/'target';prefix=target/module.PREFIX.lstrip('/')
            helpers=prefix/'libexec/wpe-webkit-2.0';helpers.mkdir(parents=True)
            (prefix/'lib').mkdir()
            for name in ('WPEWebProcess','WPENetworkProcess'):
                p=helpers/name;p.write_bytes(b'synthetic fixture only');p.chmod(0o755)
            (prefix/'lib/libWPEWebKit-2.0.so.1').write_bytes(b'synthetic fixture only')
            cache=Path(d)/'CMakeCache.txt'
            cache.write_text('\n'.join(f'{k}:STRING={v}' for k,v in module.REQUIRED.items()))
            self.assertTrue(module.verify(cache,target)['verified'])
            cache.write_text(cache.read_text().replace('ENABLE_BUBBLEWRAP_SANDBOX:STRING=ON','ENABLE_BUBBLEWRAP_SANDBOX:STRING=OFF'))
            with self.assertRaisesRegex(ValueError,'SANDBOX'):module.verify(cache,target)
if __name__=='__main__':unittest.main()
