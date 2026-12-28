#!/usr/bin/env python3
"""Local .43.4 trial: use exact .43.3 packages, keep the verified runtime boundary."""
import hashlib,json,os,re,shutil,stat,subprocess,sys,tarfile,zipfile
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from qualify_image import inventory
P=Path('/root/rgds0434-tube-gpu-20261228')
B=Path('/root/rgds0433-tube-permissions-20261228')
R=Path('/home/rgdsqa/tube-0433-runtime-20261228')
OUT=Path('/mnt/g/RGDS-Tube-AIO-0.8.0.43.4-trial')
SRC=Path(__file__).resolve().parents[1]
NEW='0.8.0.43.4'
PIN={'rgds':'f4e621f42ae457810aa12a27b4ccae556679884d01863434dfc65c15c07e2b24','rgds-plus':'5909f4b2a61c9d43f22ec619dae2f943e1b33b1635cbcc22d88724b3f8e47849'}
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
oldimage=R/'tube-rgds-runtime-candidate.squashfs';oldtree=R/'tube-rgds-runtime-candidate.verity'
assert h(oldimage)=='04d4631aedbef2a07dfa2ffe5a84aaa4c47fd20dab8e42bcde3632e61c92431d'
assert h(oldtree)=='da3da893f200be0801ae2dec2ef6ac966e2105969e676e324e7b280de9367eb4'
stage=P/'runtime-stage';readback=P/'runtime-readback'
run('unsquashfs','-no-progress','-processors','3','-d',stage,oldimage,umask=0)
before=inventory(stage);assert before==inventory(R/'readback')
binary=stage/'app/bin/tube-rgds-wpe';shutil.copyfile(P/'tube-rgds-wpe-target',binary);binary.chmod(0o755)
now=inventory(stage);assert delta(before['files'],now['files'])=={'app/bin/tube-rgds-wpe'}
now['files'].pop('runtime-manifest.json');(stage/'runtime-manifest.json').write_text(json.dumps(now,sort_keys=True,indent=2))
image=P/'tube-rgds-runtime-candidate.squashfs';tree=P/'tube-rgds-runtime-candidate.verity'
run('mksquashfs',stage,image,'-noappend','-all-root','-no-xattrs','-comp','zstd','-processors','3','-no-progress')
run('unsquashfs','-no-progress','-processors','2','-d',readback,image,umask=0);assert inventory(readback)==inventory(stage)
blocks=image.stat().st_size//4096;assert image.stat().st_size==blocks*4096
salt=h(image);opts=['--no-superblock','--format=1','--hash=sha256','--data-block-size=4096','--hash-block-size=4096',f'--data-blocks={blocks}',f'--salt={salt}']
log=run('veritysetup','format',*opts,image,tree,capture_output=True,text=True).stdout
root_hash=re.search(r'^Root hash:\s+([0-9a-f]{64})$',log,re.M).group(1)
run('veritysetup','verify',*opts,image,tree,root_hash)
bad=P/'tampered-runtime-fixture';shutil.copyfile(image,bad)
with bad.open('r+b') as f:f.seek(4096);b=f.read(1);f.seek(4096);f.write(bytes([b[0]^1]))
assert subprocess.run(['veritysetup','verify',*opts,str(bad),str(tree),root_hash],capture_output=True).returncode!=0
receipt=json.loads((R/'evidence/verity-receipt.json').read_text());receipt.update(data_blocks=blocks,root_hash=root_hash,salt=salt,trial_enabled=True,tampered_rejected=True,image={'bytes':image.stat().st_size,'sha256':h(image)},tree={'bytes':tree.stat().st_size,'sha256':h(tree)})
side=OUT/'Tube-AIO-RGDS-runtime-SD.zip'
with zipfile.ZipFile(side,'x',zipfile.ZIP_STORED) as z:
    for f in (image,tree):z.write(f,'banana/tube-runtime/'+f.name)
with zipfile.ZipFile(side) as z:assert z.testzip() is None
(OUT/'runtime-receipt.json').write_text(json.dumps(receipt,indent=2)+'\n')
(OUT/'SHA256SUMS-runtime.txt').write_text(h(side)+'  '+side.name+'\n')
print('RUNTIME_VERIFIED',root_hash,h(side),flush=True)
for board,sha in PIN.items():
    name0=f'banana-{board}-0.8.0.43.3.update';orig=B/name0
    assert h(B/(name0+'.tar'))==sha
    sums={n:v for v,n in (l.split() for l in (orig/'sha256sums').read_text().splitlines())}
    assert all(h(orig/n)==v for n,v in sums.items())
    root=P/f'stage-{board}';verify=P/f'readback-{board}';comp=P/f'root-{board}.squashfs'
    run('unsquashfs','-no-progress','-processors','3','-d',root,orig/'rootfs.squashfs',umask=0)
    before=inv(root);assert before==inv(B/f'readback-{board}')
    version=root/'etc/banana/version';assert version.read_text().strip()=='0.8.0.43.3';version.write_text(NEW+'\n')
    pin=root/'etc/banana/tube-runtime-pin.json';assert json.loads(pin.read_text())['root_hash']=='a23e2b80a225e3c8c15378bc382b2841ab58b2d1fbf7967edee2dcb7a3699bbf';pin.write_text(json.dumps(receipt,indent=2)+'\n')
    own=root/'usr/libexec/banana/tube/standalone-owner';shutil.copyfile(P/'tube-rgds-standalone-owner-target',own)
    helper=root/'usr/libexec/banana/tube/render_access.py';assert not helper.exists();shutil.copyfile(SRC/'render_access.py',helper);helper.chmod(0o644)
    rc=root/'etc/init.d/rcS';content=rc.read_text();line='    modprobe -a panfrost rtw88_8821cs 2>/dev/null\n';assert content.count(line)==1
    rc.write_text(content.replace(line,line+'    # Private Tube trial: only the dedicated GPU render device, not KMS cards.\n    /usr/bin/python3 -B -E -s /usr/libexec/banana/tube/render_access.py </dev/null >> /run/banana/tube-gpu.log 2>&1 || :\n'))
    font=root/'etc/fonts/fonts.conf';assert not font.exists() and not font.parent.exists();font.parent.mkdir(mode=0o755);shutil.copyfile(SRC/'fonts.conf',font);font.chmod(0o644)
    for rel in ('usr/share/banana/banana/fonts/Inter-Regular.ttf','usr/share/banana/easypsp-2.0/psp/assets/NotoSansCJKkr-Regular.otf','usr/lib/banana/lizahar3dsen/fonts/Pretendard-Medium.otf'):assert (root/rel).is_file()
    expected=inv(root);changes=delta(before,expected)
    assert changes=={'etc/banana/version','etc/banana/tube-runtime-pin.json','usr/libexec/banana/tube/standalone-owner','usr/libexec/banana/tube/render_access.py','etc/init.d/rcS','etc/fonts','etc/fonts/fonts.conf'},changes
    run('sh','-n',rc)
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
    result={'board':board,'version':NEW,'sha256':h(ar),'size':ar.stat().st_size,'rootfs_sha256':h(comp),'rootfs_size':comp.stat().st_size,'runtime_pin':root_hash,'base_0433_sha256':sha,'changed_paths':sorted(changes),'private_trial':True}
    (OUT/f'{board}-receipt.json').write_text(json.dumps(result,indent=2)+'\n')
    print('PACK_VERIFIED',board,h(ar),ar.stat().st_size,flush=True)
