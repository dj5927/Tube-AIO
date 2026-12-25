#!/usr/bin/env python3
"""Verify fresh relocated WPE CMake cache and installed runtime closure.
No mount, app launch, firmware modification or redistribution.
"""
from pathlib import Path
import argparse, json, re

PREFIX='/run/banana/tube-runtime'
REQUIRED={
'LIB_INSTALL_DIR':PREFIX+'/lib',
'LIBEXEC_INSTALL_DIR':PREFIX+'/libexec/wpe-webkit-2.0',
'CMAKE_INSTALL_DATADIR':PREFIX+'/share',
'DEVELOPER_MODE':'OFF',
'ENABLE_BUBBLEWRAP_SANDBOX':'ON',
'BWRAP_EXECUTABLE':'/usr/bin/bwrap',
'DBUS_PROXY_EXECUTABLE':'/usr/bin/xdg-dbus-proxy',
}
def verify(cache:Path, target:Path):
    values={}
    for line in cache.read_text().splitlines():
        m=re.fullmatch(r'([^:#=][^:=]*):[^=]+=(.*)',line)
        if m:values[m.group(1)]=m.group(2)
    for key,expected in REQUIRED.items():
        if values.get(key)!=expected:raise ValueError(f'WPE layout mismatch: {key}')
    root=target/PREFIX.lstrip('/')
    expected=[root/'libexec/wpe-webkit-2.0/WPEWebProcess',root/'libexec/wpe-webkit-2.0/WPENetworkProcess']
    for p in expected:
        if p.is_symlink() or not p.is_file() or not p.stat().st_mode&0o111:raise ValueError(f'WPE helper missing/unsafe: {p.name}')
    libs=[p for p in (root/'lib').glob('libWPEWebKit-2.0.so*') if p.is_file() and not p.is_symlink()]
    if not libs:raise ValueError('actual WPE shared library absent')
    return {'verified':True,'layout':REQUIRED,'helpers':[p.name for p in expected],'library_files':[p.name for p in libs],
            'scope':'layout only, requires real sandbox-on target execution, legal and device verification'}
if __name__=='__main__':
    ap=argparse.ArgumentParser();ap.add_argument('--cache',type=Path,required=True);ap.add_argument('--target',type=Path,required=True)
    a=ap.parse_args();print(json.dumps(verify(a.cache,a.target),indent=2))
