#!/usr/bin/env python3
"""Actual target Python + verified runtime under the hardware account ID.
Only an isolated local Linux network namespace; no physical device or web.
"""
import argparse, json, os, pathlib, socket, stat, struct, subprocess, time, urllib.request
P=pathlib.Path
p=argparse.ArgumentParser()
p.add_argument('base',type=P)
p.add_argument('runtime',type=P)
p.add_argument('scratch',type=P)
p.add_argument('--port',type=int,default=18765)
o=p.parse_args()
uid,gid=102,103
assert os.geteuid()==0
assert o.base.is_dir() and o.runtime.is_dir()
assert stat.S_IMODE(o.runtime.stat().st_mode)==0o755
assert (o.runtime/'app/preview.py').stat().st_uid==0
assert stat.S_IMODE((o.runtime/'app/preview.py').stat().st_mode)==0o644
o.scratch.mkdir(mode=0o755)
home=o.scratch/'home'; runtime=o.scratch/'app'
for d in (home,runtime):
    d.mkdir(mode=0o700);os.chown(d,uid,gid)
receipt=runtime/'preview.ready'; control=runtime/'control.sock'
drop=['setpriv','--reuid='+str(uid),'--regid='+str(gid),'--clear-groups','--no-new-privs','--']
qemu=['qemu-aarch64','-L',str(o.base),'-E','LD_LIBRARY_PATH='+str(o.base/'lib')+':'+str(o.base/'usr/lib'),'-E','PYTHONHOME='+str(o.base/'usr')]
env={'PATH':'/usr/bin:/bin:/usr/sbin:/sbin','LANG':'C.UTF-8','HOME':str(home),'XDG_RUNTIME_DIR':str(runtime)}
def run(args):subprocess.run(drop+args,env=env,check=True)
run(qemu+[str(o.base/'usr/bin/python3'),'-B','-c','import os; assert os.geteuid()==102 and os.getegid()==103'])
run(['test','-r',str(o.runtime/'app/preview.py')])
run(['test','-x',str(o.runtime/'app/bin/tube-rgds-wpe')])
run(['test','-x',str(o.runtime/'libexec/wpe-webkit-2.0/WPEWebProcess')])
check=subprocess.run(drop+['test','-w',str(o.runtime/'app/preview.py')],env=env)
assert check.returncode==1
for mode,panels,extra in [('standalone','none',[]),('in-game','single',['--owner-managed'])]:
    cmd=drop+qemu+[str(o.base/'usr/bin/python3'),'-B',str(o.runtime/'app/preview.py'),'--port',str(o.port),'--mode',mode,'--game-panels',panels,'--control-socket',str(control),'--ready-file',str(receipt),'--sd-library']+extra
    started=time.monotonic()
    with (o.scratch/(mode+'.log')).open('w+') as log:
        proc=subprocess.Popen(cmd,env=env,stdin=subprocess.DEVNULL,stdout=log,stderr=log)
        try:
            deadline=time.monotonic()+15
            while time.monotonic()<deadline and proc.poll() is None:
                if receipt.exists() and control.exists():break
                time.sleep(.025)
            assert proc.poll() is None and receipt.is_file() and control.exists(), 'server did not start'
            assert receipt.stat().st_uid==uid and stat.S_IMODE(receipt.stat().st_mode)==0o600
            assert receipt.read_text()==f'{proc.pid} {o.port}\n'
            assert control.stat().st_uid==uid and stat.S_IMODE(control.stat().st_mode)==0o600
            with socket.socket(socket.AF_UNIX,socket.SOCK_STREAM) as sock:
                sock.connect(str(control))
                pid,peer_uid,peer_gid=struct.unpack('3i',sock.getsockopt(socket.SOL_SOCKET,socket.SO_PEERCRED,12))
                assert pid==proc.pid and peer_uid==uid and peer_gid==gid
            with urllib.request.urlopen(f'http://127.0.0.1:{o.port}/api/state',timeout=3) as f:
                state=json.load(f)
            assert isinstance(state,dict) and state.get('preview') is False
            with urllib.request.urlopen(f'http://127.0.0.1:{o.port}/',timeout=3) as f:
                assert b'Tube' in f.read()
            print('ACTUAL_ARM64_NONROOT_HOST_OK',mode,'uid',peer_uid,'ready_ms',round((time.monotonic()-started)*1000),flush=True)
        finally:
            if proc.poll() is None:
                proc.terminate()
                try:proc.wait(timeout=5)
                except subprocess.TimeoutExpired:proc.kill();proc.wait()
            log.seek(0);print(log.read(),flush=True)
    assert not receipt.exists() and not control.exists()
