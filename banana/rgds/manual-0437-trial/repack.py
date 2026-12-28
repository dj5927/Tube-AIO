#!/usr/bin/env python3
"""Local .43.7 combined trial, exact .43.6 base, compact UI and matched menu/PCM runtime."""
import hashlib,json,os,re,shutil,stat,subprocess,sys,tarfile,zipfile
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from qualify_image import inventory
P=Path('/root/rgds0437-tube-combined-20261229')
B=Path('/root/rgds0436-tube-combined-20261228')
R=B
OUT=Path('/mnt/g/RGDS-Tube-AIO-0.8.0.43.7-trial')
SRC=Path(__file__).resolve().parents[1]
NEW='0.8.0.43.7'
PIN={'rgds':'6aa6043cd9825d7a0cbdd849348fb83b51012017b18033e4b244b552fe33a438','rgds-plus':'40e1d546c6379a922332982ae5f700d7aab29e8f934476316c8a7f25b80fecd4'}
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
assert h(P/'banana-ui')=='604d9456c482a80d296b47192f20ac36598e2a49c433ab79f97c9245275e87d3'
OUT.mkdir()
oldimage=R/'tube-rgds-runtime-candidate.squashfs';oldtree=R/'tube-rgds-runtime-candidate.verity'
assert h(oldimage)=='df8f39dc4e10fe41b0e6583f35dc2625e774ee07836ac8d231f0b43933825d81'
assert h(oldtree)=='aa590f520b44f20b8e4b0724570345395d7c5e76bc5766a525f0488172e66776'
stage=P/'runtime-stage';readback=P/'runtime-readback'
run('unsquashfs','-no-progress','-processors','3','-d',stage,oldimage,umask=0)
before=inventory(stage);assert before==inventory(R/'runtime-readback')
repo=SRC.parent
changed=('metadata_public.py','session.py','host_control.py','web/app.js','web/style.css')
for rel in changed:
    dst=stage/'app'/rel;assert dst.is_file() and not dst.is_symlink();shutil.copyfile(repo/rel,dst);dst.chmod(0o644)
metadata=Path('/home/tube-0437-metadata-20261229')
jar='metadata/jars/tube-public-metadata.jar'
assert h(metadata/'jars/tube-public-metadata.jar')=='4a399d23f52604948ad10e497129d4440bd03e65b26e819d5807d537f1f220ff'
shutil.copyfile(metadata/'jars/tube-public-metadata.jar',stage/jar)
source='metadata/notice/PublicMetadata.java'
shutil.copyfile(repo/'metadata_bridge/PublicMetadata.java',stage/source)
plugin='lib/alsa-lib/libasound_module_pcm_tubeprivate.so'
pcm=P/'libasound_module_pcm_tubeprivate.so'
assert pcm.is_file() and h(pcm)=='70cd0bea6eb7fa044718817febcaf2aaf06a880bbb5b66cb41125b807ca2d701'
shutil.copyfile(pcm,stage/plugin)
now=inventory(stage)
assert now['aliases']==before['aliases'] and now['directories']==before['directories']
assert delta(before['files'],now['files'])<={'app/'+r for r in changed}|{jar,source,plugin}
assert {jar,source,plugin,'app/web/app.js','app/web/style.css','app/session.py','app/host_control.py'}<=delta(before['files'],now['files'])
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
receipt=json.loads(Path('/mnt/g/RGDS-Tube-AIO-0.8.0.43.6-trial/runtime-receipt.json').read_text());receipt.update(data_blocks=blocks,root_hash=root_hash,salt=salt,trial_enabled=True,tampered_rejected=True,image={'bytes':image.stat().st_size,'sha256':h(image)},tree={'bytes':tree.stat().st_size,'sha256':h(tree)})
side=OUT/'Tube-AIO-RGDS-runtime-SD.zip'
with zipfile.ZipFile(side,'x',zipfile.ZIP_STORED) as z:
    for f in (image,tree):z.write(f,'banana/tube-runtime/'+f.name)
with zipfile.ZipFile(side) as z:assert z.testzip() is None
(OUT/'runtime-receipt.json').write_text(json.dumps(receipt,indent=2)+'\n')
(OUT/'SHA256SUMS-runtime.txt').write_text(h(side)+'  '+side.name+'\n')
print('RUNTIME_VERIFIED',root_hash,h(side),flush=True)
for board,sha in PIN.items():
    name0=f'banana-{board}-0.8.0.43.6.update';orig=B/name0
    assert h(B/(name0+'.tar'))==sha
    sums={n:v for v,n in (l.split() for l in (orig/'sha256sums').read_text().splitlines())}
    assert all(h(orig/n)==v for n,v in sums.items())
    root=P/f'stage-{board}';verify=P/f'readback-{board}';comp=P/f'root-{board}.squashfs'
    run('unsquashfs','-no-progress','-processors','3','-d',root,orig/'rootfs.squashfs',umask=0)
    before=inv(root);assert before==inv(B/f'readback-{board}')
    version=root/'etc/banana/version';assert version.read_text().strip()=='0.8.0.43.6';version.write_text(NEW+'\n')
    pin=root/'etc/banana/tube-runtime-pin.json';assert json.loads(pin.read_text())['root_hash']=='234d7b76ed1889a3ced1040adef7f5854ae82aa09185d89021725a4ddd67e409';pin.write_text(json.dumps(receipt,indent=2)+'\n')
    ui=root/'usr/bin/banana-ui';assert ui.is_file() and not ui.is_symlink();shutil.copyfile(P/'banana-ui',ui)
    expected=inv(root);changes=delta(before,expected)
    assert changes=={'etc/banana/version','etc/banana/tube-runtime-pin.json','usr/bin/banana-ui'},changes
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
    result={'board':board,'version':NEW,'sha256':h(ar),'size':ar.stat().st_size,'rootfs_sha256':h(comp),'rootfs_size':comp.stat().st_size,'runtime_pin':root_hash,'base_0436_sha256':sha,'changed_paths':sorted(changes),'private_trial':True}
    (OUT/f'{board}-receipt.json').write_text(json.dumps(result,indent=2)+'\n')
    print('PACK_VERIFIED',board,h(ar),ar.stat().st_size,flush=True)
