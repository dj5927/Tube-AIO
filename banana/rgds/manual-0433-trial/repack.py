#!/usr/bin/env python3
# Full local OTA; exact .43.2 root + corrected permissions-only runtime pin.
import hashlib,json,os,shutil,stat,subprocess,tarfile,zipfile
from pathlib import Path
P=Path('/root/rgds0433-tube-permissions-20261228')
B=Path('/root/rgds0432-tube-cache-20261228')
OUT=Path('/mnt/g/RGDS-Tube-AIO-0.8.0.43.3-trial')
R=Path('/home/rgdsqa/tube-0433-runtime-20261228')
NEW='0.8.0.43.3'
PIN={'rgds':'cff661fcce563f940c67fb37d5707f9045a4b311781998c3c3a0671fafaf837a','rgds-plus':'4bdf80092840a051039051c59f0009a9e7e32c248494954ea63a979e28b7ea62'}
PINPATH='etc/banana/tube-runtime-pin.json'
def h(p):
 with p.open('rb') as f:return hashlib.file_digest(f,'sha256').hexdigest()
def run(*cmd,**kw):subprocess.run(list(map(str,cmd)),check=True,**kw)
def inv(root):
 out={}
 for p in root.rglob('*'):
  st=p.lstat();v=(stat.S_IMODE(st.st_mode),st.st_uid,st.st_gid)
  xa=tuple((n,os.getxattr(p,n,follow_symlinks=False)) for n in sorted(os.listxattr(p,follow_symlinks=False)))
  if p.is_symlink():v=('link',*v,os.readlink(p),xa)
  elif p.is_dir():v=('dir',*v,xa)
  elif p.is_file():v=('file',*v,st.st_size,h(p),xa)
  else:raise RuntimeError(('unexpected entry',p))
  out[p.relative_to(root).as_posix()]=v
 return out
def safe(p):assert p.is_file() and not p.is_symlink() and p.resolve()==p and p.stat().st_nlink==1,p
def delta(a,b):return {k for k in a.keys()|b.keys() if a.get(k)!=b.get(k)}


assert not OUT.exists()
OUT.mkdir()
receipt=json.loads((R/'evidence/verity-receipt.json').read_text())
assert receipt['root_hash']=='a23e2b80a225e3c8c15378bc382b2841ab58b2d1fbf7967edee2dcb7a3699bbf'
assert receipt['tampered_rejected'] is True
for kind,suffix in [('image','squashfs'),('tree','verity')]:
 f=R/f'tube-rgds-runtime-candidate.{suffix}'
 assert h(f)==receipt[kind]['sha256'] and f.stat().st_size==receipt[kind]['bytes']
receipt['trial_enabled']=True
side=OUT/'Tube-AIO-RGDS-runtime-SD.zip'
with zipfile.ZipFile(side,'x',zipfile.ZIP_STORED) as z:
 for ext in ('squashfs','verity'):
  f=R/f'tube-rgds-runtime-candidate.{ext}'
  z.write(f,'banana/tube-runtime/'+f.name)
with zipfile.ZipFile(side) as z:
 assert z.testzip() is None
 for name in z.namelist():
  with z.open(name) as stream:assert hashlib.file_digest(stream,'sha256').hexdigest()==h(R/Path(name).name)
(OUT/'SHA256SUMS-runtime.txt').write_text(h(side)+'  '+side.name+'\n')
(OUT/'runtime-receipt.json').write_text(json.dumps(receipt,indent=2)+'\n')
print('RUNTIME_ZIP_VERIFIED',h(side),side.stat().st_size,flush=True)
for board in PIN:
 print('START',board,flush=True)
 name0=f'banana-{board}-0.8.0.43.2.update'
 orig=B/name0
 assert h(B/(name0+'.tar'))==PIN[board]
 sums={n:sha for sha,n in (l.split() for l in (orig/'sha256sums').read_text().splitlines())}
 assert all(h(orig/n)==sha for n,sha in sums.items())
 root=P/f'stage-{board}'; read=P/f'readback-{board}'; comp=P/f'root-{board}.squashfs'
 run('unsquashfs','-no-progress','-processors','3','-d',root,orig/'rootfs.squashfs',umask=0)
 before=inv(root); assert before==inv(B/f'readback-{board}')
 dst=root/PINPATH;safe(dst)
 old=json.loads(dst.read_text())
 assert old['root_hash']=='3d4a2410df80560d712dc9e0d467b373e2dd85cf0d6cfd1a15bec846a8495ccf'
 for k in ('algorithm','format','superblock','data_block_size','hash_block_size','trial_enabled'):
  assert old[k]==receipt[k],k
 dst.write_text(json.dumps(receipt,indent=2)+'\n')
 v=root/'etc/banana/version';safe(v);assert v.read_text().strip()=='0.8.0.43.2';v.write_text(NEW+'\n')
 expected=inv(root);assert delta(before,expected)=={PINPATH,'etc/banana/version'}
 print('COMPRESS',board,flush=True)
 run('nice','-n','10','mksquashfs',root,comp,'-noappend','-comp','zstd','-Xcompression-level','15','-b','262144','-no-progress','-processors','3')
 assert comp.stat().st_size<=512*1024*1024
 run('unsquashfs','-no-progress','-processors','2','-d',read,comp,umask=0)
 assert inv(read)==expected
 assert json.loads((read/PINPATH).read_text())==receipt
 name=f'banana-{board}-{NEW}.update'
 pkg=P/name;pkg.mkdir()
 for n in sums:shutil.copyfile(comp if n=='rootfs.squashfs' else orig/n,pkg/n)
 shutil.copyfile(orig/'board',pkg/'board');(pkg/'VERSION').write_text(NEW+'\n')
 new_sums={n:h(pkg/n) for n in sums}
 assert all(new_sums[n]==sums[n] for n in sums if n!='rootfs.squashfs')
 (pkg/'sha256sums').write_text(''.join(f'{sha}  {n}\n' for n,sha in new_sums.items()))
 ar=P/(name+'.tar')
 with tarfile.open(ar,'x:') as f:f.add(pkg,arcname=name)
 with tarfile.open(ar) as f:
  assert set(m.name for m in f.getmembers())=={name}|{f'{name}/{x.name}' for x in pkg.iterdir()}
  for n in sums:
   with f.extractfile(f'{name}/{n}') as stream:assert hashlib.file_digest(stream,'sha256').hexdigest()==new_sums[n]
 dest=OUT/ar.name
 with dest.open('xb') as d,ar.open('rb') as s:shutil.copyfileobj(s,d,1024*1024)
 sha=h(ar);assert h(dest)==sha
 (OUT/f'SHA256SUMS-{board}.txt').write_text(f'{sha}  {dest.name}\n')
 result={'board':board,'version':NEW,'sha256':sha,'archive':ar.name,'size':ar.stat().st_size,'rootfs_size':comp.stat().st_size,'rootfs_sha256':new_sums['rootfs.squashfs'],'base_0432_sha256':PIN[board],'runtime_pin':receipt['root_hash'],'sidecar_zip_sha256':h(side),'changed_paths':sorted(delta(before,expected)),'unchanged_paths':len(expected)-2,'private_trial':True}
 (OUT/f'{board}-receipt.json').write_text(json.dumps(result,indent=2)+'\n')
 print('PACK_VERIFIED',board,sha,ar.stat().st_size,comp.stat().st_size,flush=True)
