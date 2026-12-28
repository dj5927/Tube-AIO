#!/usr/bin/env python3
""".43.5 touch-only manual OTA, exact .43.4 runtime and kernel unchanged."""
import hashlib,json,os,shutil,stat,subprocess,tarfile
from pathlib import Path
P=Path('/root/rgds0435-tube-touch-20261228')
B=Path('/root/rgds0434-tube-gpu-20261228')
OUT=Path('/mnt/g/RGDS-Tube-AIO-0.8.0.43.5-trial')
NEW='0.8.0.43.5'
PIN={'rgds':'fc1e67cc76d1d6f34d6ac8c100b0d0c31f86529687a189ed848f71774c030487','rgds-plus':'b391a10a9f3bc0709b7f12b62bb7d3b7ba0b41205e8f5ace0af884cf36989a6f'}
def h(p):
    with p.open('rb') as f:return hashlib.file_digest(f,'sha256').hexdigest()
def run(*cmd,**kw):return subprocess.run(list(map(str,cmd)),check=True,**kw)
def inv(root):
    out={}
    for p in root.rglob('*'):
        s=p.lstat();v=(stat.S_IMODE(s.st_mode),s.st_uid,s.st_gid)
        x=tuple((n,os.getxattr(p,n,follow_symlinks=False)) for n in sorted(os.listxattr(p,follow_symlinks=False)))
        if p.is_symlink():v=('link',*v,os.readlink(p),x)
        elif p.is_dir():v=('dir',*v,x)
        elif p.is_file():v=('file',*v,h(p),x)
        else:raise RuntimeError(p)
        out[p.relative_to(root).as_posix()]=v
    return out
def delta(a,b):return {k for k in a.keys()|b.keys() if a.get(k)!=b.get(k)}
assert os.geteuid()==0 and not OUT.exists()
OUT.mkdir()
owner=P/'tube-rgds-standalone-owner-target';assert owner.is_file()
for board,sha in PIN.items():
    name0=f'banana-{board}-0.8.0.43.4.update';orig=B/name0
    assert h(B/(name0+'.tar'))==sha
    sums={n:v for v,n in (l.split() for l in (orig/'sha256sums').read_text().splitlines())}
    assert all(h(orig/n)==v for n,v in sums.items())
    root=P/f'stage-{board}';verify=P/f'readback-{board}';comp=P/f'root-{board}.squashfs'
    run('unsquashfs','-no-progress','-processors','3','-d',root,orig/'rootfs.squashfs',umask=0)
    before=inv(root);assert before==inv(B/f'readback-{board}')
    version=root/'etc/banana/version';assert version.read_text().strip()=='0.8.0.43.4';version.write_text(NEW+'\n')
    pin=root/'etc/banana/tube-runtime-pin.json';assert json.loads(pin.read_text())['root_hash']=='c1d5744893587960119065c168b76fb1bd18ab245e77741ae49aab22e416cabf'
    own=root/'usr/libexec/banana/tube/standalone-owner';assert own.is_file() and not own.is_symlink();shutil.copyfile(owner,own)
    expected=inv(root);changes=delta(before,expected)
    assert changes=={'etc/banana/version','usr/libexec/banana/tube/standalone-owner'},changes
    print('COMPRESS',board,flush=True)
    run('nice','-n','10','mksquashfs',root,comp,'-noappend','-comp','zstd','-Xcompression-level','15','-b','262144','-no-progress','-processors','3')
    assert comp.stat().st_size<=512*1024*1024
    run('unsquashfs','-no-progress','-processors','2','-d',verify,comp,umask=0);assert inv(verify)==expected
    name=f'banana-{board}-{NEW}.update';pkg=P/name;pkg.mkdir()
    for n in sums:shutil.copyfile(comp if n=='rootfs.squashfs' else orig/n,pkg/n)
    shutil.copyfile(orig/'board',pkg/'board');(pkg/'VERSION').write_text(NEW+'\n')
    new_sums={n:h(pkg/n) for n in sums};assert all(new_sums[n]==sums[n] for n in sums if n!='rootfs.squashfs')
    (pkg/'sha256sums').write_text(''.join(f'{x}  {n}\n' for n,x in new_sums.items()))
    ar=P/(name+'.tar')
    with tarfile.open(ar,'x:') as f:f.add(pkg,arcname=name)
    with tarfile.open(ar) as f:
        assert set(m.name for m in f.getmembers())=={name}|{f'{name}/{x.name}' for x in pkg.iterdir()}
        for n,x in new_sums.items():
            with f.extractfile(f'{name}/{n}') as stream:assert hashlib.file_digest(stream,'sha256').hexdigest()==x
    dest=OUT/ar.name
    with dest.open('xb') as d,ar.open('rb') as s:shutil.copyfileobj(s,d,1024*1024)
    assert h(dest)==h(ar)
    (OUT/f'SHA256SUMS-{board}.txt').write_text(h(dest)+'  '+dest.name+'\n')
    result={'board':board,'version':NEW,'sha256':h(ar),'size':ar.stat().st_size,'rootfs_sha256':h(comp),'rootfs_size':comp.stat().st_size,'runtime_pin':json.loads(pin.read_text())['root_hash'],'runtime_unchanged':True,'base_0434_sha256':sha,'changed_paths':sorted(changes),'owner_sha256':h(owner),'private_trial':True}
    (OUT/f'{board}-receipt.json').write_text(json.dumps(result,indent=2)+'\n')
    print('PACK_VERIFIED',board,h(ar),ar.stat().st_size,flush=True)
