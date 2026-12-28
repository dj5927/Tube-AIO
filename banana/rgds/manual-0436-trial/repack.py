#!/usr/bin/env python3
"""Local .43.6 combined trial, exact .43.5 base and sealed metadata runtime."""
import hashlib,json,os,re,shutil,stat,subprocess,sys,tarfile,zipfile
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from qualify_image import inventory
P=Path('/root/rgds0436-tube-combined-20261228')
B=Path('/root/rgds0435-tube-touch-20261228')
R=Path('/root/rgds0434-tube-gpu-20261228')
OUT=Path('/mnt/g/RGDS-Tube-AIO-0.8.0.43.6-trial')
SRC=Path(__file__).resolve().parents[1]
NEW='0.8.0.43.6'
PIN={'rgds':'9edda3f445ab450b8e117cf37f254a312511326e719cda0ecfa42357e1ec44da','rgds-plus':'241e4305b212d7ed4762a548a7f419b89c42acf761292fe581c209868f1788f8'}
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
assert h(oldimage)=='1c9f6cfb6a69dab05588c4282a9d907c9fd7866db92672eec2dd282aaa12f7f6'
assert h(oldtree)=='508625f6de6d7c01051cb14ad2c7f45a38e338592eba7677b5b08833f03ee339'
stage=P/'runtime-stage';readback=P/'runtime-readback'
run('unsquashfs','-no-progress','-processors','3','-d',stage,oldimage,umask=0)
before=inventory(stage);assert before==inventory(R/'runtime-readback')
repo=SRC.parent
changed=('preview.py','metadata_public.py','session.py','library_store.py','web/app.js','web/style.css','web/index.html','web/hangul.js')
for rel in changed:
    dst=stage/'app'/rel;shutil.copyfile(repo/rel,dst);dst.chmod(0o644)
metadata=Path('/home/tube-0436-metadata-20261228')
assert h(Path('/mnt/g/RGDS-Tube-AIO-0436-cache/OpenJDK17U-jre_aarch64_linux_hotspot_17.0.21.1_2.tar.gz'))=='ed968eb2cde06ba38c3d957956cab7faced9181aaeebed4904f89e2e6efa8d11'
for sub in ('jre','jars'):
    shutil.copytree(metadata/sub,stage/'metadata'/sub,symlinks=True)
for p in (stage/'metadata').rglob('*'):
    if p.is_symlink():continue
    p.chmod(0o755 if p.is_dir() or p.stat().st_mode&0o111 else 0o644)
notice=stage/'metadata/notice';notice.mkdir(mode=0o755)
source=Path('/mnt/d/GPT/TubeAIO-1.0.16')
for rel in ('THIRD_PARTY_NOTICES.md','docs/licenses/NewPipeExtractor-GPL-3.0.txt','docs/licenses/Media3-Apache-2.0.txt'):
    shutil.copyfile(source/rel,notice/Path(rel).name)
shutil.copyfile(repo/'metadata_bridge/PublicMetadata.java',notice/'PublicMetadata.java')
(notice/'runtime-provenance.txt').write_text('Private owner trial. Temurin JRE 17.0.21.1+2 aarch64 official release; source https://github.com/adoptium/temurin17-binaries/releases/tag/jdk-17.0.21.1%2B2 . JRE legal notices retained. Metadata only; official embedded player. No public binary redistribution authorized.\n')
now=inventory(stage)
assert all(k.startswith('metadata/') or k in {'app/'+r for r in changed} for k in delta(before['files'],now['files']))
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
receipt=json.loads(Path('/mnt/g/RGDS-Tube-AIO-0.8.0.43.4-trial/runtime-receipt.json').read_text());receipt.update(data_blocks=blocks,root_hash=root_hash,salt=salt,trial_enabled=True,tampered_rejected=True,image={'bytes':image.stat().st_size,'sha256':h(image)},tree={'bytes':tree.stat().st_size,'sha256':h(tree)})
side=OUT/'Tube-AIO-RGDS-runtime-SD.zip'
with zipfile.ZipFile(side,'x',zipfile.ZIP_STORED) as z:
    for f in (image,tree):z.write(f,'banana/tube-runtime/'+f.name)
with zipfile.ZipFile(side) as z:assert z.testzip() is None
(OUT/'runtime-receipt.json').write_text(json.dumps(receipt,indent=2)+'\n')
(OUT/'SHA256SUMS-runtime.txt').write_text(h(side)+'  '+side.name+'\n')
print('RUNTIME_VERIFIED',root_hash,h(side),flush=True)
for board,sha in PIN.items():
    name0=f'banana-{board}-0.8.0.43.5.update';orig=B/name0
    assert h(B/(name0+'.tar'))==sha
    sums={n:v for v,n in (l.split() for l in (orig/'sha256sums').read_text().splitlines())}
    assert all(h(orig/n)==v for n,v in sums.items())
    root=P/f'stage-{board}';verify=P/f'readback-{board}';comp=P/f'root-{board}.squashfs'
    run('unsquashfs','-no-progress','-processors','3','-d',root,orig/'rootfs.squashfs',umask=0)
    before=inv(root);assert before==inv(B/f'readback-{board}')
    version=root/'etc/banana/version';assert version.read_text().strip()=='0.8.0.43.5';version.write_text(NEW+'\n')
    pin=root/'etc/banana/tube-runtime-pin.json';assert json.loads(pin.read_text())['root_hash']=='c1d5744893587960119065c168b76fb1bd18ab245e77741ae49aab22e416cabf';pin.write_text(json.dumps(receipt,indent=2)+'\n')
    own=root/'usr/libexec/banana/tube/standalone-owner';shutil.copyfile(P/'tube-rgds-standalone-owner-target',own)
    ui=root/'usr/bin/banana-ui';assert ui.is_file() and not ui.is_symlink();shutil.copyfile(P/'banana-ui',ui)
    expected=inv(root);changes=delta(before,expected)
    assert changes=={'etc/banana/version','etc/banana/tube-runtime-pin.json','usr/libexec/banana/tube/standalone-owner','usr/bin/banana-ui'},changes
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
    result={'board':board,'version':NEW,'sha256':h(ar),'size':ar.stat().st_size,'rootfs_sha256':h(comp),'rootfs_size':comp.stat().st_size,'runtime_pin':root_hash,'base_0435_sha256':sha,'changed_paths':sorted(changes),'private_trial':True}
    (OUT/f'{board}-receipt.json').write_text(json.dumps(result,indent=2)+'\n')
    print('PACK_VERIFIED',board,h(ar),ar.stat().st_size,flush=True)
