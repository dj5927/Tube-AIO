"""Actual cross-language Unix control socket; no media/device access."""
import os, subprocess, tempfile, sys
from pathlib import Path
from threading import Lock
from session import Session
from host_control import HostControl
assert os.geteuid()==0, 'test-only root owner'
with tempfile.TemporaryDirectory() as d:
    s=Session();s.configure('in-game','single')
    path=Path(d)/'control.sock'
    host=HostControl(path,s,Lock(),owner_managed=True)
    try:
        subprocess.run([sys.argv[1],str(path)],check=True,timeout=5)
        assert not s.opened and not s.selected
    finally:host.close()

# Exercise the actual browser HTTP entrypoint too: native owner may begin;
# HTTP cannot acquire display ownership but can relinquish it.
import socket, json, time
from urllib.request import Request, urlopen
from urllib.error import HTTPError
with tempfile.TemporaryDirectory() as d:
    path=Path(d)/'control.sock'
    with socket.socket() as s:s.bind(('127.0.0.1',0));port=s.getsockname()[1]
    base=f'http://127.0.0.1:{port}'
    script=Path(__file__).resolve().parents[1]/'preview.py'
    p=subprocess.Popen([sys.executable,str(script),'--port',str(port),'--mode','in-game','--game-panels','single','--control-socket',str(path),'--owner-managed'],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    try:
        for _ in range(100):
            try:
                with urlopen(base+'/api/state',timeout=.2) as r: json.load(r)
                if path.exists():break
            except OSError:pass
            time.sleep(.03)
        else:raise AssertionError('owner-managed HTTP did not start')
        def post(action):
            return json.load(urlopen(Request(base+'/api/action',data=json.dumps({'action':action}).encode(),headers={'Origin':base,'Content-Type':'application/json'},method='POST'),timeout=2))
        def ask(op):
            with socket.socket(socket.AF_UNIX,socket.SOCK_STREAM) as c:
                c.connect(str(path));c.sendall(json.dumps({'op':op}).encode()+b'\n');return c.makefile('rb').readline().decode().split()
        try:post('open');raise AssertionError('web opened native session')
        except HTTPError as e:assert e.code==400
        assert ask('native_begin')[2:]==['1','100','100']
        assert post('close')['opened'] is False
        assert ask('native_state')[2:]==['0','100','0']
        try:post('open');raise AssertionError('web reopened native session')
        except HTTPError as e:assert e.code==400
    finally:p.terminate();p.wait(timeout=5)
print('TUBE_OWNER_MANAGED_HTTP_OK browser close allowed, browser open denied, game gain restored')
