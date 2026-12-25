import json, os, socket, subprocess, sys, tempfile, time, unittest
from pathlib import Path
from urllib.request import urlopen, Request
from urllib.error import HTTPError

class TestHTTP(unittest.TestCase):
    def test_loopback_and_policy(self):
        with socket.socket() as sock:sock.bind(('127.0.0.1',0));port=sock.getsockname()[1]
        base=f'http://127.0.0.1:{port}'
        script=Path(__file__).resolve().parents[1]/'preview.py'
        with tempfile.TemporaryFile() as log:
            p=subprocess.Popen([sys.executable,str(script),'--port',str(port),'--mode','in-game','--game-panels','single'],stdout=log,stderr=log)
            try:
                for _ in range(80):
                    try:
                        with urlopen(base+'/api/state',timeout=.2) as r: s=json.load(r);break
                    except OSError:time.sleep(.04)
                else:self.fail('host did not start')
                self.assertFalse(s['opened']);self.assertIsNone(s['video_panel'])
                def post(action,value=None,origin=base):
                    req=Request(base+'/api/action',data=json.dumps({'action':action,'value':value}).encode(),headers={'Origin':origin,'Content-Type':'application/json'},method='POST')
                    with urlopen(req,timeout=2) as r:return json.load(r)
                with self.assertRaises(HTTPError) as e:post('open',origin='https://evil.example')
                self.assertEqual(e.exception.code,403)
                with self.assertRaises(HTTPError) as e:post('preview_mode',{'mode':'standalone','game_panels':'none'})
                self.assertEqual(e.exception.code,400)
                self.assertEqual(post('open')['video_panel'],'lower');self.assertEqual(post('audio','game')['gains']['video'],0)
            finally:p.terminate();p.wait(timeout=5)

if __name__=='__main__':unittest.main()
