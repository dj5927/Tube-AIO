#!/usr/bin/env python3
# Local manual OTA only; verified .43.1 input, preserve kernel/runtime/other payloads.
import hashlib,json,os,shutil,stat,subprocess,tarfile
from pathlib import Path
P=Path('/root/rgds0432-tube-cache-20261228')
B=Path('/root/rgds043-tube-ota-trial-20261228')
OUT=Path('/mnt/g/RGDS-Tube-AIO-0.8.0.43.2-trial')
SCRIPT=Path(__file__).resolve().parents[1]/'tube-standalone-app.sh'
OWNER=P/'standalone-owner'
NEW='0.8.0.43.2'
PIN={'rgds':'a6a19e2fbcbdd7d5801879b2d40e810f5b4b02c9233a8b67653620a042edd40a','rgds-plus':'7bc61b7770f87139de69562d7d989649c61370e707c7ba3331f29263ef69d628'}
APP='usr/share/banana/apps/Tube-AIO (BananaOS).sh'
BIN='usr/libexec/banana/tube/standalone-owner'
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

assert h(OWNER)=='ab1d4aed2c9185475b4728f2a70c922b8eba8afc2aa1108738b72679c75f5d1d'
assert not OUT.exists()
OUT.mkdir()
for board in PIN:
 print('START',board,flush=True)
 name0=f'banana-{board}-0.8.0.43.1.update'
 orig=B/name0
 assert h(B/(name0+'.tar'))==PIN[board]
 sums={n:sha for sha,n in (l.split() for l in (orig/'sha256sums').read_text().splitlines())}
 assert all(h(orig/n)==sha for n,sha in sums.items())
 root=P/f'stage-{board}'; read=P/f'readback-{board}'; comp=P/f'root-{board}.squashfs'
 run('unsquashfs','-no-progress','-processors','3','-d',root,orig/'rootfs.squashfs',umask=0)
 before=inv(root); assert before==inv(B/f'readback-{board}')
 for rel,src in [(APP,SCRIPT),(BIN,OWNER)]:
  dst=root/rel;safe(dst);shutil.copyfile(src,dst);assert h(dst)==h(src)
 v=root/'etc/banana/version';safe(v);assert v.read_text().strip()=='0.8.0.43.1';v.write_text(NEW+'\n')
 expected=inv(root);assert delta(before,expected)=={APP,BIN,'etc/banana/version'}
 run('sh','-n',root/APP)
 print('COMPRESS',board,flush=True)
 run('nice','-n','10','mksquashfs',root,comp,'-noappend','-comp','zstd','-Xcompression-level','15','-b','262144','-no-progress','-processors','3')
 assert comp.stat().st_size<=512*1024*1024
 run('unsquashfs','-no-progress','-processors','2','-d',read,comp,umask=0)
 assert inv(read)==expected
 run('qemu-aarch64','-L',read,read/'lib/ld-linux-aarch64.so.1','--library-path',str(read/'lib')+':'+str(read/'usr/lib'),'--list',read/BIN)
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
   with f.extractfile(f'{name}/{n}') as src:assert hashlib.file_digest(src,'sha256').hexdigest()==new_sums[n]
 dest=OUT/ar.name
 with dest.open('xb') as d,ar.open('rb') as s:shutil.copyfileobj(s,d,1024*1024)
 sha=h(ar);assert h(dest)==sha
 (OUT/f'SHA256SUMS-{board}.txt').write_text(f'{sha}  {dest.name}\n')
 receipt={'board':board,'version':NEW,'sha256':sha,'archive':ar.name,'size':ar.stat().st_size,'rootfs_size':comp.stat().st_size,'rootfs_sha256':new_sums['rootfs.squashfs'],'base_0431_sha256':PIN[board],'owner_sha256':h(OWNER),'wrapper_sha256':h(SCRIPT),'changed_paths':sorted(delta(before,expected)),'unchanged_paths':len(expected)-3,'private_trial':True}
 (OUT/f'{board}-receipt.json').write_text(json.dumps(receipt,indent=2)+'\n')
 print('PACK_VERIFIED',board,sha,ar.stat().st_size,comp.stat().st_size,flush=True)
