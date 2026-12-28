"""Private Unix socket interface for a future BananaUI supervisor.

Only same UID/root peers in a private, owned runtime directory may configure
mode, force the panel to close, or read the current per-stream audio intent.
No display, device, game, network or global mixer operation is performed here.
"""
from __future__ import annotations
import json, os, socket, socketserver, stat, struct
from pathlib import Path
from threading import Thread


def dispatch_host(req, session, lock, peer_uid: int, owner_uid: int, owner_managed: bool = False, on_change=None) -> dict:
    if peer_uid not in (0, owner_uid):
        return {'ok':False,'error':'unauthorized host peer'}
    try:
        op=req['op']
        if owner_managed and peer_uid != 0:
            raise ValueError('native owner only')
        with lock:
            if op=='native_begin':
                if not owner_managed or session.mode!='in-game' or session.game_panels!='single':
                    raise ValueError('explicit single-screen owner session required')
                session.action('open')
            elif op=='native_close':session.action('close')
            elif op=='native_state':pass
            elif op in ('native_suspend','native_resume'):
                if not owner_managed:raise ValueError('native owner only')
                session.menu_suspend(op=='native_suspend')
            elif op=='configure':session.configure(req['mode'],req['game_panels'])
            elif op=='close':session.action('close')
            elif op!='snapshot':raise ValueError('unsupported host operation')
            if on_change is not None and op not in ('native_state','snapshot'):on_change(session)
            if op.startswith('native_'):
                g=session.gains
                # Native caller needs only a bounded control receipt, never
                # video IDs, names or any account information.
                return {'ok':True,'native':(session.revision,int(session.opened and session.available),100 if session.mode=='in-game' and not session.opened else g['game'],g['video'])}
            return {'ok':True,'state':session.snapshot()}
    except (ValueError,TypeError,KeyError) as exc:
        return {'ok':False,'error':str(exc)}


class HostControl:
    def __init__(self, path: Path, session, lock, owner_managed=False, on_change=None):
        path=path.absolute(); parent=path.parent
        if not parent.exists(): parent.mkdir(mode=0o700, parents=False)
        info=parent.lstat()
        if not stat.S_ISDIR(info.st_mode) or info.st_uid!=os.getuid() or info.st_mode&0o077:
            raise ValueError('control socket requires an owned private directory')
        if path.exists() or path.is_symlink(): raise ValueError('control socket already exists')
        uid=os.getuid()
        class Handler(socketserver.StreamRequestHandler):
            def handle(self):
                self.request.settimeout(2)
                _, peer_uid, _ = struct.unpack('3i', self.request.getsockopt(socket.SOL_SOCKET,socket.SO_PEERCRED,struct.calcsize('3i')))
                if peer_uid not in (0,uid):return
                try:
                    line=self.rfile.readline(4097)
                    if not line:return
                    if len(line)>4096 or not line.endswith(b'\n'):raise ValueError('bounded JSON line required')
                    response=dispatch_host(json.loads(line),session,lock,peer_uid,uid,owner_managed,on_change)
                except (ValueError,TypeError,KeyError) as exc:response={'ok':False,'error':str(exc)}
                if 'native' in response:
                    self.wfile.write(('TUBE1 %d %d %d %d\n' % tuple(response['native'])).encode('ascii'))
                else:self.wfile.write(json.dumps(response,ensure_ascii=False).encode()+b'\n')
        self.server=socketserver.ThreadingUnixStreamServer(str(path),Handler);self.server.daemon_threads=True
        path.chmod(0o600); self.path=path; self.identity=path.lstat().st_ino
        self.thread=Thread(target=self.server.serve_forever,daemon=True);self.thread.start()
    def close(self):
        self.server.shutdown();self.server.server_close();self.thread.join(timeout=2)
        try:
            info=self.path.lstat()
            if info.st_ino==self.identity and stat.S_ISSOCK(info.st_mode):self.path.unlink()
        except FileNotFoundError:pass
