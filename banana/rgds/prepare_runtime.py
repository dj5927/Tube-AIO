#!/usr/bin/env python3
"""Read-only RG DS Buildroot metadata recipe; no packages or firmware built."""
from __future__ import annotations
import argparse, hashlib, json, subprocess
from pathlib import Path

PIN_RGDS='68c50cf057f88a7c596839e26c0acea32e3a907c'
PIN_BR='679b9ead7620bbf193620d1ebf56f53c1764d37a'
ROOTS=('wpewebkit','sdl2','bubblewrap','xdg-dbus-proxy','gst1-plugins-base','gst1-plugins-good','gst1-plugins-bad','gst1-libav')
HERE=Path(__file__).resolve().parent

def head(path):return subprocess.check_output(['git','-C',str(path),'rev-parse','HEAD'],text=True).strip()
def digest(v):return hashlib.sha256(json.dumps(v,sort_keys=True,separators=(',',':')).encode()).hexdigest()
def prepare(rgds,br,out):
    rgds,br,out=map(Path,(rgds,br,out));rgds=rgds.resolve();br=br.resolve();out=out.resolve()
    if head(rgds)!=PIN_RGDS or head(br)!=PIN_BR:raise ValueError('exact reviewed source commits required')
    if out.exists():raise ValueError('new metadata output directory required')
    out.mkdir();dl=out/'dl-empty';dl.mkdir()
    base=(rgds/'buildroot/configs/banana_rgds_defconfig').read_text()
    results={}
    for label,extra in [('baseline',''),('support',(HERE/'runtime-support.defconfig').read_text()),('runtime',(HERE/'runtime-build.defconfig').read_text())]:
        dst=out/label;dst.mkdir();config=out/(label+'.defconfig');config.write_text(base+'\n'+extra)
        args=['make','-s','-C',str(br),'O='+str(dst),'BR2_EXTERNAL='+str(rgds/'buildroot'),'BR2_DL_DIR='+str(dl),'BR2_CMAKE_CANDIDATES=']
        subprocess.run(args+['BR2_DEFCONFIG='+str(config),'defconfig'],check=True)
        raw=subprocess.check_output(args+['show-info']);(out/(label+'.json')).write_bytes(raw)
        results[label]=json.loads(raw)
        conf=(dst/'.config').read_text()
        if label=='runtime':
            required=('BR2_PACKAGE_WPEWEBKIT','BR2_PACKAGE_WPEWEBKIT_SANDBOX','BR2_PACKAGE_WPEWEBKIT_MULTIMEDIA','BR2_PACKAGE_WPEBACKEND_FDO','BR2_PACKAGE_BUBBLEWRAP','BR2_PACKAGE_XDG_DBUS_PROXY')
            if not all(k+'=y' in conf.splitlines() for k in required):raise ValueError('runtime option silently dropped')
    if any(dl.iterdir()):raise ValueError('unexpected download in metadata-only run')
    closure=set()
    def visit(name):
        if name in closure:return
        item=results['runtime'][name];closure.add(name)
        for dep in item.get('dependencies',[]):visit(dep)
    for name in ROOTS:visit(name)
    if 'linux' in closure:raise ValueError('runtime target closure unexpectedly includes Linux kernel')
    baseline=set(results['baseline'])
    receipt={'source':PIN_RGDS,'buildroot':PIN_BR,'metadata_only':True,'baseline_count':len(baseline),'support_added':sorted(set(results['support'])-baseline),'runtime_added':sorted(set(results['runtime'])-baseline),'runtime_removed':sorted(baseline-set(results['runtime'])),'runtime_count':len(results['runtime']),'runtime_roots':ROOTS,'runtime_dependency_closure':sorted(closure),'versions':{n:results['runtime'][n].get('version') for n in ('wpewebkit','wpebackend-fdo','bubblewrap','xdg-dbus-proxy','sdl2')},'dependency_graph_sha256':digest({n:sorted(results['runtime'][n].get('dependencies',[])) for n in sorted(closure)})}
    (out/'receipt.json').write_text(json.dumps(receipt,indent=2)+'\n');return receipt

if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('--rgds',required=True);p.add_argument('--buildroot',required=True);p.add_argument('--out',required=True);args=p.parse_args();print(json.dumps(prepare(args.rgds,args.buildroot,args.out),indent=2))
