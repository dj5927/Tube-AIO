#!/usr/bin/env python3
import hashlib,json,os,shutil,stat,subprocess,tarfile
from pathlib import Path
P=Path('/root/rgds043-tube-ota-trial-20261228'); B=Path('/root/rgds043-20261228'); T=Path('/root'); K=T/'rgds042-tube-kernel-payload-20261228'; OUT=Path('/mnt/g/RGDS-Tube-AIO-0.8.0.43.1-trial'); NEW='0.8.0.43.1'
PIN={'rgds':'9484233040bf7f1e898e0aade2d48fe9d5566652acae82f22fd5359dc8aea7f4','rgds-plus':'6957d1afca4c1ae965dcd7d56b5ea3f1323a8b54469ed60817641d9d74a3433d'}
TUBEPIN={'rgds':'4c0573ff1693d0f909ee90da07f86fc20e2b4a39bc572308d42dadba058ef64a'}
REPLACE={'etc/init.d/rcS','etc/banana/settings.conf','usr/libexec/banana/zram','usr/bin/bananafront','usr/libexec/banana/run-bananafront'}
KERNEL='9277af51be1156eaaf01fd2a71860a32e8c498738b3257f900577cbb9a376ad1'
SIDE='95384c5a194da82a1f3bd48a6c091aea53b8fa25dd32d961675bb5019b12b5bf'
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
assert h(K/'Image')==KERNEL
assert h(T/'rgds042-tube-ui-trial-20261228/ui/src/settings_defaults.cpp')==h(B/'firmware/ui/src/settings_defaults.cpp')
for board in PIN:
 print('START',board,flush=True)
 orig=B/f'banana-{board}-0.8.0.43.update'; assert h(orig.with_suffix('.update.tar'))==PIN[board]
 sums={n:sha for sha,n in (l.split() for l in (orig/'sha256sums').read_text().splitlines())}; assert all(h(orig/n)==sha for n,sha in sums.items())
 prev=T/f'rgds042-tube-trial-20261228-{board}'; r=json.loads((prev/'assembly-receipt.json').read_text()); assert r['board']==board and r['source_commit']=='e57e4221f021591fc4586fe8ed61c01303d4d3c0' and r['runtime']['root_hash']=='3d4a2410df80560d712dc9e0d467b373e2dd85cf0d6cfd1a15bec846a8495ccf'
 assert h(prev/'rootfs.squashfs')==r['rootfs_sha256']; assert h(T/'rgds042'/f'final-{board}.squashfs')==r['base_sha256']; assert all(h(prev/'readback'/rel)==digest for rel,digest in r['helpers'].items())
 root=P/f'stage-{board}'; read=P/f'readback-{board}'; comp=P/f'root-{board}.squashfs'; run('unsquashfs','-no-progress','-processors','3','-d',root,prev/'rootfs.squashfs',umask=0)
 before=inv(root); assert before==inv(prev/'readback')
 b42=inv(T/'rgds042'/f'final-readback-{board}'); b43=inv(B/f'readback-{board}'); assert delta(b42,b43)==REPLACE|{'etc/banana/version','usr/bin/banana-ui'}
 for rel in REPLACE:
  assert before[rel]==b42[rel],rel
  dst=root/rel;safe(dst);shutil.copyfile(B/f'readback-{board}'/rel,dst);assert h(dst)==h(B/f'readback-{board}'/rel)
 v=root/'etc/banana/version';safe(v);assert v.read_text().strip()=='0.8.0.42';v.write_text(NEW+'\n')
 expected=inv(root);assert delta(before,expected)==REPLACE|{'etc/banana/version'}
 assert delta(b43,expected)==delta(b42,before)|{'etc/banana/version'},'unexpected merged delta'
 for rel in REPLACE:assert expected[rel]==b43[rel],rel
 assert expected['usr/bin/banana-ui']==before['usr/bin/banana-ui']
 print('COMPRESS',board,flush=True)
 run('nice','-n','10','mksquashfs',root,comp,'-noappend','-comp','zstd','-Xcompression-level','15','-b','262144','-no-progress','-processors','3')
 assert comp.stat().st_size<=512*1024*1024
 run('unsquashfs','-no-progress','-processors','2','-d',read,comp,umask=0);assert inv(read)==expected
 for rel in ['usr/bin/bananafront','usr/bin/banana-ui','usr/libexec/banana/tube/standalone-owner','usr/bin/bwrap','usr/bin/xdg-dbus-proxy','usr/bin/setpriv','sbin/losetup','usr/sbin/dmsetup']:
  run('qemu-aarch64','-L',read,read/'lib/ld-linux-aarch64.so.1','--library-path',str(read/'lib')+':'+str(read/'usr/lib'),'--list',read/rel)
 for rel in ['etc/init.d/rcS','etc/init.d/rcK','usr/bin/banana-ui-session','usr/libexec/banana/run-bananafront','usr/libexec/banana/zram']:
  run('sh','-n',read/rel)
 # Immutable trial runtime pin and locked nonlogin account preserved exactly.
 assert expected['etc/banana/tube-runtime-pin.json']==before['etc/banana/tube-runtime-pin.json']; assert expected['etc/passwd']==before['etc/passwd']
 name=f'banana-{board}-{NEW}.update'; pkg=P/name;pkg.mkdir()
 for n in sums:
  src=comp if n=='rootfs.squashfs' else K/'Image' if n=='Image' else orig/n
  if n.endswith('.dtb'):assert h(K/n)==sums[n]
  shutil.copyfile(src,pkg/n)
 shutil.copyfile(orig/'board',pkg/'board'); (pkg/'VERSION').write_text(NEW+'\n')
 new_sums={n:h(pkg/n) for n in sums};assert all(new_sums[n]==sums[n] for n in sums if n not in ('Image','rootfs.squashfs'))
 (pkg/'sha256sums').write_text(''.join(f'{sha}  {n}\n' for n,sha in new_sums.items()))
 assert set(x.name for x in pkg.iterdir())==set(sums)|{'board','VERSION','sha256sums'}
 ar=P/(name+'.tar')
 with tarfile.open(ar,'x:') as f:f.add(pkg,arcname=name)
 with tarfile.open(ar) as f:
  assert set(m.name for m in f.getmembers())=={name}|{f'{name}/{x.name}' for x in pkg.iterdir()}
  for n in sums:
   with f.extractfile(f'{name}/{n}') as src:assert hashlib.file_digest(src,'sha256').hexdigest()==new_sums[n]
 OUT.mkdir(exist_ok=True);dest=OUT/ar.name
 with dest.open('xb') as d,ar.open('rb') as s:shutil.copyfileobj(s,d,1024*1024)
 sha=h(ar);assert h(dest)==sha
 (OUT/f'SHA256SUMS-{board}.txt').write_text(f'{sha}  {dest.name}\n')
 receipt={'board':board,'version':NEW,'sha256':sha,'archive':ar.name,'size':ar.stat().st_size,'rootfs_size':comp.stat().st_size,'rootfs_sha256':new_sums['rootfs.squashfs'],'base_043_sha256':PIN[board],'tube_source':r['source_commit'],'tube_root_sha256':r['rootfs_sha256'],'kernel_sha256':KERNEL,'private_trial':True,'modified_from_043':sorted(delta(b43,expected)),'merged_043_files':sorted(REPLACE),'untouched_043_paths':len(expected)-len(delta(b43,expected)), 'tube_runtime_pin':r['runtime']['root_hash']}
 (OUT/f'{board}-receipt.json').write_text(json.dumps(receipt,indent=2)+'\n');print('PACK_VERIFIED',board,sha,ar.stat().st_size,comp.stat().st_size,flush=True)
side=T/'rgds042-tube-full-trial-20261228/Tube-AIO-RGDS-runtime-SD.zip';assert h(side)==SIDE
with (OUT/side.name).open('xb') as d,side.open('rb') as s:shutil.copyfileobj(s,d,1024*1024)
assert h(OUT/side.name)==SIDE
(OUT/'SHA256SUMS-runtime.txt').write_text(f'{SIDE}  {side.name}\n')
