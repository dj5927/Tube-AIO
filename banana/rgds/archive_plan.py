#!/usr/bin/env python3
"""Hash-locked, target-only Buildroot source archive plan/verification."""
from __future__ import annotations
import argparse, hashlib, json, re
from pathlib import Path

HASH_RE=re.compile(r'\s*(sha256|sha512)\s+([0-9a-f]+)\s+(\S+)\s*$')

def plan(metadata:Path, buildroot:Path, external:Path):
    info=json.loads((metadata/'runtime.json').read_text())
    receipt=json.loads((metadata/'receipt.json').read_text())
    expected=receipt['runtime_dependency_closure'];result={}
    for name in expected:
        d=info[name];hashes={}
        for h in d.get('hashes',[]):
            p=Path(h);p=(p if p.is_absolute() else buildroot/p).resolve()
            if not (p.is_relative_to(buildroot.resolve()) or p.is_relative_to(external.resolve())):raise ValueError('hash path outside exact source')
            if not p.is_file():raise ValueError(f'missing hash file: {name}')
            for line in p.read_text().splitlines():
                m=HASH_RE.fullmatch(line)
                if m:
                    algo,hs,filename=m.groups()
                    if len(hs)!={'sha256':64,'sha512':128}[algo]:raise ValueError('invalid hash length')
                    key=(filename,algo)
                    if key in hashes and hashes[key]!=hs:raise ValueError('conflicting source hash')
                    hashes[key]=hs
        for entry in d.get('downloads',[]):
            source=entry['source'];directory=d['dl_dir']
            if not re.fullmatch(r'[A-Za-z0-9._+@-]+',source) or not re.fullmatch(r'[A-Za-z0-9._+@-]+',directory):raise ValueError('unsafe archive name')
            selected={algo:hs for (fn,algo),hs in hashes.items() if fn==source}
            if not selected:raise ValueError(f'no pinned archive hash: {name}/{source}')
            k=f'{directory}/{source}'
            if k in result and result[k]!=selected:raise ValueError('archive hash mismatch between packages')
            result[k]=selected
    return result

def verify(entries,dl:Path):
    dl=dl.resolve(); result=[]
    # The freshly created Buildroot DL directory may have regular package locks,
    # but no undeclared archives or symlinks should enter this lane.
    for p in dl.rglob('*'):
        if p.is_symlink():raise ValueError('unexpected download symlink')
        if p.is_file() and p.name!='.lock' and not p.name.endswith('.lock') and p.relative_to(dl).as_posix() not in entries:
            raise ValueError('unexpected downloaded file: '+p.relative_to(dl).as_posix())
    for key,hashes in sorted(entries.items()):
        p=dl/key
        if p.is_symlink() or not p.is_file() or not p.resolve().is_relative_to(dl):raise ValueError(f'archive missing/unsafe: {key}')
        h={name:hashlib.new(name) for name in set(hashes)|{'sha256'}}
        with p.open('rb') as f:
            for chunk in iter(lambda:f.read(1024*1024),b''):
                for obj in h.values():obj.update(chunk)
        actual={name:obj.hexdigest() for name,obj in h.items()}
        if any(actual[a]!=v for a,v in hashes.items()):raise ValueError(f'hash mismatch: {key}')
        result.append({'path':key,'bytes':p.stat().st_size,'sha256':actual['sha256'],'pinned_hashes':hashes})
    return result

if __name__=='__main__':
    a=argparse.ArgumentParser();a.add_argument('--metadata',type=Path,required=True);a.add_argument('--buildroot',type=Path,required=True);a.add_argument('--external',type=Path,required=True);a.add_argument('--dl',type=Path);args=a.parse_args();entries=plan(args.metadata,args.buildroot,args.external)
    out={'count':len(entries),'archives':verify(entries,args.dl) if args.dl else entries,'bytes_verified':bool(args.dl)};print(json.dumps(out,indent=2,sort_keys=True))
