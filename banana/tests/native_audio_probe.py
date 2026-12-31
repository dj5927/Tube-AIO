"""Offline generated-video fixture: exact ARM64 native audio worker -> scoped
PCM protocol. No network or third-party media. Paced credit receiver mirrors
the owner; independent audio_service_test covers the actual gain mixer.
"""
import argparse
import math
import os
from pathlib import Path
import select
import socket
import struct
import subprocess
import tempfile
import time
import shutil

p=argparse.ArgumentParser()
p.add_argument("--lib",required=True,type=Path)
p.add_argument("--base",required=True,type=Path)
p.add_argument("--worker",required=True,type=Path)
p.add_argument("--fixture",required=True,type=Path)
p.add_argument("--cpu",default="",help="Optional QEMU CPU model (e.g. cortex-a53 for Duo Lite)")
o=p.parse_args()
assert os.geteuid()==0
uid,gid=102,103
root=Path("/run/banana")
made_root=not root.exists()
if made_root:root.mkdir(mode=0o755)
assert root.is_dir() and root.stat().st_uid==0 and not root.stat().st_mode&0o022
import secrets
base=root/("tube-session-"+secrets.token_hex(3));base.mkdir(mode=0o711)
app=base/"app";video=base/"video"
app.mkdir(mode=0o700);os.chown(app,uid,gid)
video.mkdir(mode=0o710);os.chown(video,0,gid)
endpoint=video/"video.sock";config=app/"tube-video.conf";tone=app/"tone.mp4"
listener=socket.socket(socket.AF_UNIX,socket.SOCK_SEQPACKET)
proc=None
try:
    listener.bind(str(endpoint));os.chown(endpoint,0,gid);endpoint.chmod(0o660)
    listener.listen(4);listener.setblocking(False)
    config.write_text('pcm.!default { type tubeprivate socket "'+str(endpoint)+'" generation 2 }\n')
    os.chown(config,uid,gid);config.chmod(0o600)
    shutil.copyfile(o.fixture,tone);os.chown(tone,uid,gid);tone.chmod(0o600)
    drop=["setpriv","--reuid="+str(uid),"--regid="+str(gid),"--clear-groups","--no-new-privs","--"]
    env={"PATH":"/usr/bin:/bin","LANG":"C.UTF-8","HOME":str(app),"XDG_RUNTIME_DIR":str(app),"ALSA_CONFIG_PATH":str(config)}
    cmd=drop+["qemu-aarch64"]+(["-cpu",o.cpu] if o.cpu else [])+["-L",str(o.base),str(o.base/"lib/ld-linux-aarch64.so.1"),
              "--library-path",str(o.lib)+":"+str(o.base/"lib")+":"+str(o.base/"usr/lib"),str(o.worker)]
    with tempfile.TemporaryFile() as log:
        proc=subprocess.Popen(cmd,env=env,stdout=log,stderr=log,stdin=subprocess.PIPE)
        proc.stdin.write((str(tone)+'\n').encode());proc.stdin.flush()
        clients={};ready=False;start=None;nextbeat=0;phases=[[],[],[],[]];flushes=0
        pulse=time.monotonic();until=pulse+20;last=-1
        while time.monotonic()<until:
            wall=time.monotonic()
            # Worker says ready only after the actual first broker credit.
            if not ready:
                ready=b"ready\n" in os.pread(log.fileno(),4096,0)
                if ready:start=wall;nextbeat=0
            elapsed=(wall-start) if ready else -1
            if ready and not proc.stdin.closed:
                if elapsed<.8:phase=0;position=elapsed;play=1;gain=100
                elif elapsed<1.35:phase=1;position=.8;play=0;gain=100
                elif elapsed<2.15:phase=2;position=.8+elapsed-1.35;play=1;gain=50
                elif elapsed<3.0:phase=3;position=3.+elapsed-2.15;play=1;gain=100
                else:proc.stdin.close();phase=-1
                if phase>=0 and (phase!=last or wall>=nextbeat):
                    proc.stdin.write(f'{position:.3f} {play} {gain} {wall:.6f}\n'.encode());proc.stdin.flush()
                    nextbeat=wall+.2;last=phase
            for peer in select.select([listener,*clients],[],[],.002)[0]:
                if peer==listener:
                    c,_=listener.accept()
                    _,peer_uid,peer_gid=struct.unpack("3i",c.getsockopt(socket.SOL_SOCKET,socket.SO_PEERCRED,12))
                    assert (peer_uid,peer_gid)==(uid,gid)
                    c.setblocking(False);clients[c]=[0,0];continue
                try:raw=peer.recv(2048)
                except ConnectionResetError:raw=b""
                if not raw:peer.close();del clients[peer];continue
                gen,count,reserved=struct.unpack_from("<QII",raw)
                assert gen==2
                if count==0:
                    assert reserved==0x464c5348 and len(raw)==16
                    clients[peer][1]=clients[peer][0];flushes+=1
                else:
                    assert 0<count<=240 and reserved==0 and len(raw)==16+count*4
                    data=struct.unpack_from("<"+"h"*(count*2),raw,16)
                    clients[peer][0]+=count
                    # Exclude transition/ramp windows, then verify silence
                    # while paused and different native per-source gains.
                    if .2<elapsed<.75:phases[0].extend(data)
                    elif 1.05<elapsed<1.3:phases[1].extend(data)
                    elif 1.55<elapsed<2.1:phases[2].extend(data)
                    elif 2.4<elapsed<2.9:phases[3].extend(data)
            wall=time.monotonic();ticks=int((wall-pulse)*200);pulse+=ticks*.005
            if ticks:
                for peer,counts in clients.items():
                    counts[1]=min(counts[0],counts[1]+240*ticks)
                    try:peer.send(struct.pack("<QQII",2,counts[1],0x54554245,0))
                    except (BlockingIOError,BrokenPipeError,ConnectionResetError):pass
            if proc.poll() is not None:break
        for peer in clients:peer.close()
        if proc.poll() is None:proc.terminate();proc.wait(timeout=3)
        log.seek(0);print(log.read().decode(errors="replace")[-2000:])
        counts=[len(x) for x in phases]
        rms=[math.sqrt(sum(i*i for i in x)/len(x)) if x else 0 for x in phases]
        print("phase samples",counts,"rms",rms,"flushes",flushes,"rc",proc.returncode)
        assert ready and proc.returncode==0 and counts[0]>16000 and counts[1]==0 and counts[2]>16000 and counts[3]>12000
        assert rms[0]>100 and .35<rms[2]/rms[0]<.65 and rms[3]>.75*rms[0] and flushes>=2
        print("TUBE_NATIVE_AUDIO_ROUTE_OK ARM64 local MP4, broker credit, pause/resume/seek, 100%/50% gain, actual nonzero PCM")
finally:
    if proc is not None and proc.poll() is None:proc.kill();proc.wait()
    listener.close();shutil.rmtree(base)
    if made_root:
        try:root.rmdir()
        except OSError:pass
