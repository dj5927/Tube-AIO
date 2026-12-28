#!/usr/bin/env python3
"""Correct only filesystem permissions in the verified existing local runtime."""
import hashlib,json,os,stat,subprocess,sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from qualify_image import normalize_runtime_permissions,inventory
BASE=Path('/home/rgdsqa/tube-rgds-local-20261228/runtime/tube-rgds-runtime-candidate.squashfs')
WORK=Path('/home/rgdsqa/tube-0433-runtime-20261228')
def sha(p):
    with p.open('rb') as f:return hashlib.file_digest(f,'sha256').hexdigest()
def run(*a):subprocess.run(list(map(str,a)),check=True)
assert os.geteuid()!=0
assert sha(BASE)=='90993d4f76afc487c4377b4a364fad6a4e8a9fd2984e1d71c072cda08d793cbe'
stage=WORK/'stage'
run('unsquashfs','-no-progress','-processors','2','-d',stage,BASE)
assert stat.S_IMODE(stage.stat().st_mode)==0o700
assert stat.S_IMODE((stage/'app/preview.py').stat().st_mode)==0o600
manifest=stage/'runtime-manifest.json'
old=json.loads(manifest.read_text())
normalize_runtime_permissions(stage)
now=inventory(stage)
assert old['aliases']==now['aliases']
# Prior content ledger ignores modes; verify all bytes except the updated manifest.
content={k:{'sha256':v['sha256'],'bytes':v['bytes']} for k,v in now['files'].items() if k!='runtime-manifest.json'}
assert old['files']==content
now['files'].pop('runtime-manifest.json')
manifest.write_text(json.dumps(now,sort_keys=True,indent=2))
manifest.chmod(0o644)
expected=inventory(stage)
print('PERMISSIONS_NORMALIZED',len(expected['directories']),len(expected['files']),flush=True)
image=WORK/'tube-rgds-runtime-candidate.squashfs'
run('mksquashfs',stage,image,'-noappend','-all-root','-no-xattrs','-comp','zstd','-processors','3','-no-progress')
check=WORK/'readback'
run('unsquashfs','-no-progress','-processors','2','-d',check,image)
assert inventory(check)==expected
assert image.stat().st_size%4096==0
print('RUNTIME_IMAGE_VERIFIED',sha(image),image.stat().st_size,flush=True)
