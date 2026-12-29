#!/usr/bin/env python3
"""Loopback-only Tube-AIO Banana development host. No DRM or game PCM access."""
from __future__ import annotations
import argparse, time
from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler
import json, os, signal, stat
from pathlib import Path
from threading import Lock
from urllib.parse import urlsplit, parse_qs
from session import Session
from library_store import LibraryStore, SdLibraryStore
from metadata_api import MetadataAPI
from metadata_public import PublicMetadata, game_lite, java_run, ListingUnavailable
from host_control import HostControl

WEB = Path(__file__).resolve().parent / 'web'


# Never hold the session lock while resolving media. At most one small JVM
# runs for playback, and a stale selection never receives a stream.
def resolve_playback(key, mode):
    from metadata_public import RUNTIME
    import subprocess
    home = os.environ.get('HOME', '/tmp')
    tmp = os.environ.get('XDG_RUNTIME_DIR', home)
    env = dict(PATH='/usr/bin:/bin', LANG='C.UTF-8', HOME=home, TMPDIR=tmp)
    cmd = [str(RUNTIME/'jre/bin/java'), '-Xms8m', '-Xmx96m', '-XX:+UseSerialGC',
           '-XX:ActiveProcessorCount=1', '-Djava.awt.headless=true',
           '-Djava.io.tmpdir='+tmp, '-cp', str(RUNTIME/'jars/*'),
           'PlaybackSource', key, mode]
    try:
        result = java_run(cmd, game_lite(mode), env=env, timeout=32, check=True,
                                stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
        urls = result.stdout.decode('ascii').splitlines()
        if len(urls) not in (1, 2): return None
        for url in urls:
            u = urlsplit(url)
            if (len(url)>16384 or u.scheme!='https' or not u.hostname or
                not u.hostname.endswith('.googlevideo.com') or u.username is not None
                or u.port is not None): return None
        return {'video':urls[0], 'audio':urls[1] if len(urls)==2 else None}
    except (OSError, ValueError, subprocess.SubprocessError):
        return None


def retry_delay(seconds):
    # Only after a failed fetch. Link-up can precede the default route.
    # Do not gate the first request or exclude IPv6-only networks.
    time.sleep(seconds)
    for _ in range(6):
        try:
            routes=Path('/proc/net/route').read_text().splitlines()[1:]
            if any(len(row)>3 and row[1]=='00000000' and int(row[3],16)&1
                   for row in map(str.split,routes)):return
        except (ValueError,OSError):return
        time.sleep(.5)

RECOVERABLE = (-signal.SIGSEGV, -signal.SIGPIPE, 10)

class DirectAudio:
    """One native decoder for the already selected authorized source.

    Only private owner state can choose the PCM scope; browser heartbeats
    carry bounded clock/control values, never URLs or an audio device.
    """
    def __init__(self):
        from threading import RLock
        from concurrent.futures import ThreadPoolExecutor
        self.lock = RLock()
        # Linux PR_SET_PDEATHSIG tracks the spawning thread, not merely
        # the process. A per-request HTTP thread exits after replying.
        # Keep the decoder parent thread alive for the host lifetime.
        self.spawner = ThreadPoolExecutor(max_workers=1, thread_name_prefix="tube-audio-owner")
        self.stopped = False
        self.worker = None
        self.sequence = self.serial = -1
        self.position = 0
        self.playing = False
        self.epoch = 0
        self.source = None
        self.retry_used = False
        self.recovering = False
        self.failure = 0
        self.pipe_errors = 0

    @staticmethod
    def _reap(p):
        import subprocess
        try:
            if p.poll() is None:
                p.terminate()
                try: p.wait(timeout=.3)
                except subprocess.TimeoutExpired:
                    p.kill()
                    p.wait()
        except OSError:
            pass
        for stream in (p.stdin,p.stdout):
            try: stream.close()
            except (AttributeError,OSError): pass

    def close(self, wait=True, sequence=None):
        from threading import Thread
        with self.lock:
            if sequence is not None and self.sequence!=sequence:return
            p,self.worker=self.worker,None
            self.epoch+=1
            self.sequence=self.serial=-1
            self.source=None;self.retry_used=False;self.recovering=False;self.failure=0
            self.playing=False;self.position=0;self.pipe_errors=0
        if p is None:return
        try:p.stdin.close()
        except OSError:pass
        # Native owner control has an 80 ms reply budget. Don't wait for
        # decoder process teardown on that menu/close control thread.
        if wait:self._reap(p)
        else:Thread(target=self._reap,args=(p,),daemon=True).start()

    def shutdown(self):
        with self.lock:
            self.stopped = True
        self.close()
        self.spawner.shutdown(wait=True)

    def start(self, seq, source):
        self.close()
        with self.lock:
            if self.stopped:return False
            self.sequence=seq;self.source=dict(source);epoch=self.epoch;self.launch_error=None
        success=self._launch(seq,source,epoch)
        if not success:
            with self.lock:
                if self.epoch==epoch:self.failure=1
        return success

    def _launch(self, seq, source, epoch):
        import subprocess, select, time
        root=Path('/run/banana/tube-runtime')
        binary=root/'app/bin/tube-direct-audio'
        run=os.environ.get('XDG_RUNTIME_DIR')
        home=os.environ.get('HOME')
        if not binary.is_file() or not run or not home:return False
        url=source.get('audio') or source.get('video')
        if not isinstance(url,str):return False
        try:
            u=urlsplit(url)
            if (len(url)>16384 or u.scheme!='https' or not u.hostname or
                not u.hostname.endswith('.googlevideo.com') or u.username is not None
                or u.port is not None or u.fragment or any(ord(c)<33 or ord(c)>126 for c in url)):return False
        except ValueError:return False
        env=dict(PATH='/usr/bin:/bin', HOME=home, LANG='C.UTF-8', XDG_RUNTIME_DIR=run,
                 LD_LIBRARY_PATH=str(root/'lib'), ALSA_CONFIG_PATH=run+'/tube-video.conf')
        p=None
        try:
            with self.lock:
                if self.stopped or self.epoch!=epoch or self.sequence!=seq:return False
                p=self.spawner.submit(subprocess.Popen,[str(binary)],stdin=subprocess.PIPE,
                    stdout=subprocess.PIPE,stderr=None,env=env,bufsize=0).result()
                self.worker=p;self.playing=False;self.pipe_errors=0
            encoded=(url+'\n').encode('ascii')
            with self.lock:
                if self.worker is not p:return False
                # The bounded source line may exceed the pipe's capacity.
                # Decoder launch must not hold the native UI session lock.
            sent=0;deadline=time.monotonic()+12
            os.set_blocking(p.stdin.fileno(),False)
            while sent<len(encoded):
                left=deadline-time.monotonic()
                if left<=0 or not select.select([],[p.stdin],[],left)[1]:raise OSError('source pipe timeout')
                try:n=os.write(p.stdin.fileno(),encoded[sent:])
                except BlockingIOError:continue
                if n<=0:raise OSError('source pipe closed')
                sent+=n
            # The worker acknowledges only after opening the audio decoder
            # and receiving a private broker credit. A spawn alone is not
            # enough to mute the browser's audio.
            answer=b''
            while b'\n' not in answer and len(answer)<64:
                ready,_,_=select.select([p.stdout],[],[],max(0,deadline-time.monotonic()))
                part=os.read(p.stdout.fileno(),64-len(answer)) if ready else b''
                if not part:break
                answer+=part
            with self.lock:
                success=self.worker is p and p.poll() is None and answer==b'ready\n'
            if not success:self._discard_launch(p,epoch)
            return success
        except (OSError,ValueError,subprocess.SubprocessError):
            if p is not None:self._discard_launch(p,epoch)
            return False

    def _discard_launch(self,p,epoch):
        with self.lock:
            if self.epoch!=epoch or self.worker is not p:return
            self.worker=None
            self.launch_error=p.poll()
        self._reap(p)

    def _recover(self,seq,source,epoch,old):
        # One local restart per cooldown, same selected source.
        # No media resolution, alternate client, refusal retry or new URL.
        self._reap(old)
        success=self._launch(seq,source,epoch)
        with self.lock:
            if self.epoch!=epoch:return
            self.recovering=False
            if not success:self.failure=old.returncode or 1
            print("Tube audio: crash recovery " + ("ready" if success else "failed"),flush=True)

    def _command(self, session, playing):
        import time
        p=self.worker
        if p is None:return {}
        if p.poll() is not None:
            if p.returncode in RECOVERABLE and not self.retry_used and self.source is not None:return {}
            return {'audio_error':p.returncode or 1}
        gain=100 if session.mode=='in-game' else session.gains['video']
        try:
            # This short pipe record fits PIPE_BUF, so it is atomic.
            os.write(p.stdin.fileno(),
                f'{self.position/1000:.3f} {int(playing)} {gain} {time.monotonic():.6f}\n'.encode('ascii'))
            self.playing=playing;self.pipe_errors=0
        except BlockingIOError:
            pass # transient backpressure; next heartbeat carries fresh state
        except BrokenPipeError:
            # Exit status may not yet be observable at the pipe-close boundary.
            self.pipe_errors+=1
            if self.pipe_errors<=2:return {}
            return {'audio_error':13}
        except OSError:
            # The child can exit after poll() but before write(). Let the next
            # heartbeat classify SIGSEGV; never mask an actual access failure.
            if p.poll() in RECOVERABLE and not self.retry_used and self.source is not None:return {}
            return {'audio_error':13}
        return {}

    def tick(self, session, value):
        with self.lock:
            if value.get('sequence')!=self.sequence or session.sequence!=self.sequence:return {}
            pos,serial=value.get('ms'),value.get('serial')
            if type(pos)!=int or not 0<=pos<=86400000 or type(serial)!=int or not self.serial<serial<=2**53-1:return {}
            self.serial=serial;self.position=pos
            playing=bool(value.get('playing') is True and session.opened and not session.menu_suspended and session.resume_intent)
            if self.recovering:return {"audio_recovering":True}
            if self.failure:return {"audio_error":self.failure}
            p=self.worker
            if p is None:return {}
            rc=p.poll()
            if rc is None and self.retry_used and playing and time.monotonic()-self.restarted>=30:
                self.retry_used=False
            if rc in RECOVERABLE and not self.retry_used and self.source is not None:
                if not playing:return {} # wait for a deliberate resume
                from threading import Thread
                self.restarted=time.monotonic();self.retry_used=True;self.recovering=True;self.worker=None;self.playing=False
                print(f"Tube audio: decoder rc={rc} scoped recovery mode={session.mode} position_ms={self.position}",flush=True)
                Thread(target=self._recover,args=(self.sequence,dict(self.source),self.epoch,p),daemon=True).start()
                return {"audio_recovering":True}
            if rc is not None:
                self.failure=rc or 1
                print(f"Tube audio: decoder stopped rc={self.failure} position_ms={self.position} recovered_before={self.retry_used}",flush=True)
                return {"audio_error":self.failure}
            return self._command(session,playing)

    def sync_session(self, session):
        cancel=None
        with self.lock:
            if self.worker is None and not self.recovering and self.sequence<0:return
            if self.sequence!=session.sequence or not session.opened or not session.selected:
                cancel=self.sequence
            elif self.playing and (session.menu_suspended or not session.resume_intent):
                # Real F/menu ownership signal pauses immediately, independent
                # of a hidden or delayed browser heartbeat. Only a subsequent
                # playing heartbeat may resume the decoder.
                self._command(session,False)
        if cancel is not None:self.close(wait=False,sequence=cancel)

def serve(port: int, preview: bool, mode: str, game_panels: str, control_socket: Path | None = None, owner_managed: bool = False, ready_file: Path | None = None, library_file: Path | None = None, sd_library: bool = False):
    if owner_managed and (preview or mode!="in-game" or game_panels!="single" or control_socket is None):
        raise ValueError("owner-managed mode requires explicit single-screen game and private control socket")
    session = Session(); session.configure(mode, game_panels)
    store = None
    try:
        store = LibraryStore(library_file) if library_file else SdLibraryStore() if sd_library else None
        if store:store.load(session)
    except (OSError,ValueError,TypeError,KeyError) as exc:
        # Preserve an unreadable/corrupt SD library. Playback still works
        # with session-only data, without overwriting the existing file.
        if isinstance(store,SdLibraryStore):store.close()
        store=None
        print("Tube local library unavailable; session-only", flush=True)
    key=os.environ.get('TUBE_YOUTUBE_DATA_API_KEY')
    metadata=MetadataAPI(key) if key and not preview else PublicMetadata() if not preview and PublicMetadata.available() else None
    if isinstance(metadata,PublicMetadata):
        metadata.lite=game_lite(session.mode)
    def public_fields():
        return {'preview':preview,'library_persistent':store is not None,'metadata_available':metadata is not None,
                'comments_available':isinstance(metadata,MetadataAPI)}
    requests={'search':0}
    audio = DirectAudio()
    playback_lock = Lock()
    lock = Lock()
    class Handler(BaseHTTPRequestHandler):
        def known(self,name):
            raw=parse_qs(urlsplit(self.path).query).get(name,[""])[0]
            return int(raw) if len(raw)<20 and raw.isdecimal() else None
        def reply(self, status, data, typ='application/json; charset=utf-8'):
            if isinstance(data, dict): data = json.dumps(data, ensure_ascii=False).encode()
            self.send_response(status); self.send_header('Content-Type', typ)
            self.send_header('Content-Length', str(len(data))); self.send_header('Cache-Control', 'no-store')
            self.send_header('Referrer-Policy', 'strict-origin-when-cross-origin')
            self.send_header('Content-Security-Policy', "default-src 'self'; script-src 'self' https://www.youtube.com https://s.ytimg.com; style-src 'self'; img-src 'self' data: https://i.ytimg.com; frame-src https://www.youtube.com; media-src 'self' https://*.googlevideo.com; connect-src 'self'; base-uri 'none'; form-action 'self'")
            self.end_headers(); self.wfile.write(data)
        def do_GET(self):
            if self.headers.get('Host') != f'127.0.0.1:{self.server.server_port}':
                self.reply(403, {'error':'local host required'}); return
            path = urlsplit(self.path).path
            if path == '/api/playback' and not preview:
                expected = f'http://127.0.0.1:{self.server.server_port}'
                if self.headers.get('X-Tube-Playback') != '1' or self.headers.get('Origin',expected)!=expected:
                    self.reply(403, {}); return
                sequence = self.known('sequence')
                def current():
                    return (session.opened and session.selected and sequence==session.sequence
                            and session.selected not in session.refused)
                with playback_lock:
                    with lock:
                        if not current(): self.reply(409, {}); return
                        key, mode = session.selected, session.mode
                    for attempt in range(3):
                        if attempt:
                            retry_delay(attempt)
                            with lock:
                                if not current():self.reply(409, {});return
                        source = resolve_playback(key, mode)
                        if not source:continue
                        with lock:
                            if not current() or session.selected!=key:self.reply(409, {});return
                        # An expired media URL can also fail at avformat_open_input.
                        if audio.start(sequence,source):break
                        source=None
                        if audio.launch_error!=4:break
                    with lock:
                        if not current() or session.selected!=key:
                            audio.close(wait=False,sequence=sequence);self.reply(409, {});return
                        if source:
                            audio.sync_session(session)
                            source=dict(video=source['video'],audio=None,native=True)
                    self.reply(200 if source else 503, source or {'audio_error':1})
                return

            if path == '/api/state':
                with lock:
                    state=None if self.known('since')==session.revision else session.snapshot(self.known('lib'))
                if state is None:self.reply(204,b'');return
                self.reply(200, {**state, **public_fields()}); return
            files = {'/': ('index.html','text/html; charset=utf-8'), '/app.js': ('app.js','application/javascript; charset=utf-8'), '/hangul.js': ('hangul.js','application/javascript; charset=utf-8'), '/style.css': ('style.css','text/css; charset=utf-8')}
            if path not in files: self.reply(404, {'error':'not found'}); return
            name, typ = files[path]; self.reply(200, (WEB/name).read_bytes(), typ)
        def do_POST(self):
            if urlsplit(self.path).path != '/api/action': self.reply(404, {'error':'not found'}); return
            # Browser control is strictly same-host; avoids cross-origin writes.
            origin = self.headers.get('Origin'); expected = f'http://127.0.0.1:{self.server.server_port}'
            if origin != expected or self.headers.get('Host') != f'127.0.0.1:{self.server.server_port}':
                self.reply(403, {'error':'local origin required'}); return
            try:
                n = int(self.headers.get('Content-Length','0'))
                if not 0 < n <= 4096: raise ValueError('invalid request size')
                request = json.loads(self.rfile.read(n)); name = request['action']; value = request.get('value')
                if name=='sound' and not preview and isinstance(value,dict):
                    with lock: result=audio.tick(session,value)
                    self.reply(200,result)
                    return
                if name in ('home','search','comments'):
                    if not metadata:raise ValueError('공식 YouTube Data API 키가 연결되지 않았습니다.')
                    if name in ('home','search'):
                        if not isinstance(value,dict):raise ValueError('invalid search')
                        with lock:
                            tab=session.tab;requests['search']+=1;ticket=requests['search']
                        query=value.get('query','') if name=='search' else ''
                        def listing():
                            if name!='home':return metadata.search(query,tab)
                            return metadata.home(tab) if isinstance(metadata,PublicMetadata) else metadata.search('인기 동영상' if tab=='home' else '음악' if tab=='music' else '쇼츠',tab)
                        try:rows=listing()
                        except ListingUnavailable:
                            # Association, DHCP and DNS can finish at different times.
                            retry_delay(2)
                            with lock:
                                if requests['search']!=ticket or session.tab!=tab or not session.opened:
                                    self.reply(409,{});return
                            rows=listing()
                        with lock:
                            if requests['search']==ticket and session.tab==tab:
                                session.search_rows=rows;session.search_query=query;session.search_tab=tab;session.revision+=1;session.library_revision+=1
                            result=session.snapshot(self.known('lib'))
                    else:
                        if not isinstance(metadata,MetadataAPI):raise ValueError('공식 댓글 API가 연결되지 않았습니다.')
                        with lock:key,sequence=session.selected,session.sequence
                        rows=metadata.comments(key)
                        with lock:
                            if session.sequence==sequence and session.selected==key:
                                session.comment_rows=rows;session.comment_sequence=sequence;session.revision+=1;session.library_revision+=1
                            result=session.snapshot(self.known('lib'))
                    self.reply(200,{**result,**public_fields()});return
                with lock:
                    if name == 'preview_mode':
                        if not preview: raise ValueError('host owns display policy')
                        session.configure(value['mode'], value['game_panels'])
                    elif name == 'open' and owner_managed: raise ValueError('native owner owns display launch')
                    else:
                        session.action(name, value)
                        audio.sync_session(session)
                    if store and (name in ('load','album_add','album_remove','album_play','queue_select','skip','save','like','lyrics') or name=='player_event' and isinstance(value,dict) and value.get('event') in ('state','error')):store.save(session)
                    result = session.snapshot(self.known('lib'))
                self.reply(200, {**result,**public_fields()})
            except OSError:
                self.reply(503, {'error':'로컬 보관함 저장 실패'})
            except (ValueError, KeyError, TypeError, json.JSONDecodeError) as exc:
                self.reply(400, {'error':str(exc)})
    server = ThreadingHTTPServer(('127.0.0.1',port), Handler)
    print(f'Tube-AIO Banana preview: http://127.0.0.1:{server.server_port}/?panel=preview', flush=True)
    host = None
    ready_identity = None
    try:
        host = HostControl(control_socket, session, lock, owner_managed, audio.sync_session) if control_socket else None
        if ready_file:
            parent=ready_file.parent.lstat()
            if not stat.S_ISDIR(parent.st_mode) or parent.st_uid!=os.getuid() or parent.st_mode&0o077:
                raise ValueError('ready receipt requires private owned directory')
            fd=os.open(ready_file,os.O_WRONLY|os.O_CREAT|os.O_EXCL|os.O_NOFOLLOW,0o600)
            try:
                ready_identity=os.fstat(fd).st_ino
                os.write(fd,f'{os.getpid()} {server.server_port}\n'.encode('ascii'))
            finally:os.close(fd)
        server.serve_forever()
    finally:
        server.server_close()
        audio.shutdown()
        if host:host.close()
        if ready_file and ready_identity:
            try:
                if ready_file.lstat().st_ino==ready_identity:ready_file.unlink()
            except FileNotFoundError:pass

if __name__ == '__main__':
    def terminate(_signum, _frame):
        raise SystemExit(0)
    signal.signal(signal.SIGTERM, terminate)
    p=argparse.ArgumentParser(); p.add_argument('--port', type=int, default=8765); p.add_argument('--preview',action='store_true')
    p.add_argument('--mode',choices=['standalone','in-game'],default='standalone');p.add_argument('--game-panels',choices=['none','single','dual'],default='none');p.add_argument('--control-socket',type=Path);p.add_argument('--owner-managed',action='store_true');p.add_argument('--ready-file',type=Path);p.add_argument('--library-file',type=Path);p.add_argument('--sd-library',action='store_true')
    args=p.parse_args();serve(args.port,args.preview,args.mode,args.game_panels,args.control_socket,args.owner_managed,args.ready_file,args.library_file,args.sd_library)
