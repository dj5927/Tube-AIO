"""Offline QA: actual HTTP host -> ARM64 fixture decoder -> private PCM credits.
The fixture variant differs from production only in source acceptance (an owned
local MP4 rather than HTTPS). This probe injects SIGSEGV into its own process.
It does not make network requests, play copyrighted media or test the speaker.
"""
import argparse, json, os, queue, resource, select, shutil, signal, socket, struct, subprocess, threading, time
from pathlib import Path
from http.server import ThreadingHTTPServer
from urllib.request import Request,urlopen
from unittest.mock import patch
from preview import serve

def main():
    p=argparse.ArgumentParser()
    p.add_argument('--lib',required=True,type=Path)
    p.add_argument('--base',required=True,type=Path)
    p.add_argument('--worker',required=True,type=Path)
    p.add_argument('--fixture',required=True,type=Path)
    p.add_argument('--before-frames',type=int,default=240000)
    p.add_argument('--after-frames',type=int,default=48000)
    o=p.parse_args()
    resource.setrlimit(resource.RLIMIT_CORE,(0,0))
    assert os.geteuid()==0
    uid,gid=102,103
    root=Path('/run/banana');created=not root.exists()
    if created:root.mkdir(mode=0o755)
    import secrets
    scoped=root/('tube-session-'+secrets.token_hex(3));scoped.mkdir(mode=0o711)
    app=scoped/'app';video=scoped/'video'
    app.mkdir(mode=0o700);os.chown(app,uid,gid)
    video.mkdir(mode=0o710);os.chown(video,0,gid)
    endpoint=video/'video.sock';config=app/'tube-video.conf';tone=app/'tone.mp4'
    listener=socket.socket(socket.AF_UNIX,socket.SOCK_SEQPACKET)
    stop=threading.Event();counts=[];errors=queue.Queue();children=[];servers=queue.Queue()
    current={}
    def broker():
        peers={}
        pulse=time.monotonic()
        try:
            while not stop.is_set():
                for peer in select.select([listener,*peers],[],[],.003)[0]:
                    if peer==listener:
                        c,_=listener.accept();_,u,g=struct.unpack('3i',c.getsockopt(socket.SOL_SOCKET,socket.SO_PEERCRED,12))
                        assert (u,g)==(uid,gid)
                        c.setblocking(False);counter=[0,0,0];counts.append(counter);peers[c]=counter
                        continue
                    try:raw=peer.recv(2048)
                    except ConnectionResetError:raw=b''
                    if not raw:peer.close();del peers[peer];continue
                    gen,n,res=struct.unpack_from('<QII',raw);assert gen==2
                    c=peers[peer]
                    if n==0:
                        assert res==0x464c5348 and len(raw)==16;c[1]=c[0]
                    else:
                        assert 0<n<=240 and res==0 and len(raw)==16+4*n
                        samples=struct.unpack_from('<'+'h'*(2*n),raw,16)
                        c[0]+=n;c[2]+=sum(abs(v) for v in samples)
                now=time.monotonic();ticks=int((now-pulse)*200);pulse+=ticks*.005
                if ticks:
                    for peer,c in list(peers.items()):
                        c[1]=min(c[0],c[1]+ticks*240)
                        try:peer.send(struct.pack('<QQII',2,c[1],0x54554245,0))
                        except (BlockingIOError,BrokenPipeError,ConnectionResetError):pass
        except BaseException as e:errors.put(e)
        finally:
            for peer in peers:peer.close()
    class TestServer(ThreadingHTTPServer):
        def serve_forever(self,*a,**kw):
            servers.put(self);super().serve_forever(*a,**kw)
    real_popen=subprocess.Popen;real_write=os.write;real_is_file=Path.is_file
    dummy=b'https://fixture.googlevideo.com/local-only\n'
    def spawn(_args,**kw):
        cmd=['setpriv','--reuid='+str(uid),'--regid='+str(gid),'--clear-groups','--no-new-privs','--','qemu-aarch64','-L',str(o.base),str(o.base/'lib/ld-linux-aarch64.so.1'),'--library-path',str(o.lib)+':'+str(o.base/'lib')+':'+str(o.base/'usr/lib'),str(o.worker)]
        proc=real_popen(cmd,**kw);children.append(proc);current['fd']=proc.stdin.fileno()
        return proc
    def redirect_source(fd,data):
        if fd==current.get('fd') and data==dummy:
            raw=(str(tone)+'\n').encode();assert real_write(fd,raw)==len(raw);return len(data)
        return real_write(fd,data)
    worker=None;srv=None;host=None
    try:
        listener.bind(str(endpoint));os.chown(endpoint,0,gid);endpoint.chmod(0o660);listener.listen(4);listener.setblocking(False)
        config.write_text('pcm.!default { type tubeprivate socket "'+str(endpoint)+'" generation 2 }\n');os.chown(config,uid,gid);config.chmod(0o600)
        shutil.copyfile(o.fixture,tone);os.chown(tone,uid,gid);tone.chmod(0o600)
        worker=threading.Thread(target=broker,daemon=True);worker.start()
        with patch('preview.ThreadingHTTPServer',TestServer),patch('preview.resolve_playback',return_value={'video':dummy.decode().strip(),'audio':None}) as resolve,patch('preview.PublicMetadata.available',return_value=False),patch('subprocess.Popen',side_effect=spawn),patch('os.write',side_effect=redirect_source),patch('pathlib.Path.is_file',lambda self: str(self)=='/run/banana/tube-runtime/app/bin/tube-direct-audio' or real_is_file(self)),patch.dict(os.environ,{'HOME':str(app),'XDG_RUNTIME_DIR':str(app)}):
            host=threading.Thread(target=serve,args=(0,False,'in-game','single'),daemon=True);host.start();srv=servers.get(timeout=5)
            base=f'http://127.0.0.1:{srv.server_port}'
            def post(action,value=None):
                req=Request(base+'/api/action',data=json.dumps({'action':action,'value':value}).encode(),headers={'Origin':base,'Content-Type':'application/json'},method='POST')
                with urlopen(req,timeout=5) as r:return json.load(r)
            post('open');seq=post('load','abcdefghijk')['sequence']
            req=Request(base+'/api/playback?sequence='+str(seq),headers={'X-Tube-Playback':'1','Origin':base})
            with urlopen(req,timeout=15) as r:assert json.load(r)['native']
            serial=0;start=time.monotonic()
            def tick():
                nonlocal serial
                serial+=1
                r=post('sound',{'sequence':seq,'serial':serial,'ms':int((time.monotonic()-start)*1000),'playing':True})
                assert not r.get('audio_error'),r
                if not errors.empty():raise errors.get()
                return r
            def until(condition,timeout):
                end=time.monotonic()+timeout
                while not condition():
                    assert time.monotonic()<end,(counts,[c.poll() for c in children])
                    tick();time.sleep(.20)
            try:
                until(lambda:len(counts)==1 and counts[0][0]>=o.before_frames and counts[0][2]>0,30)
                old=children[0];assert old.poll() is None
                old.send_signal(signal.SIGSEGV);assert old.wait(timeout=3)==-11
                until(lambda:len(counts)==2 and counts[1][0]>=o.after_frames and counts[1][2]>0,25)
                assert len(children)==2 and resolve.call_count==1
                assert children[1].poll() is None
                print('HTTP_ARM64_PCM_CRASH_RESUME_PASS',counts,'resolve_count',resolve.call_count,flush=True)
            finally:
                srv.shutdown();host.join(5)
    finally:
        if srv is not None and host is not None and host.is_alive():
            srv.shutdown();host.join(5)
        stop.set()
        if worker:worker.join(2)
        for child in children:
            if child.poll() is None:child.terminate();child.wait(timeout=3)
        listener.close();shutil.rmtree(scoped)
        if created:
            try:root.rmdir()
            except OSError:pass

if __name__=='__main__':main()
