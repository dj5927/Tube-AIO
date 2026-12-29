"""An HTTP request thread must not be the decoder's Linux parent thread."""
import ctypes
import os
import signal
import subprocess
import sys
import threading
import time
import unittest
from unittest.mock import patch
from preview import DirectAudio
from session import Session

@unittest.skipUnless(sys.platform == 'linux','Linux parent-death signal semantics')
class AudioRequestLifetime(unittest.TestCase):
    def test_ready_then_request_exit_keeps_audio_and_reaps_on_shutdown(self):
        audio=DirectAudio()
        self.addCleanup(audio.shutdown)
        s=Session()
        s.configure('standalone','none')
        s.action('load','abcdefghijk')
        children=[]
        real_popen=subprocess.Popen
        # No third-party media; model native worker's exact parent-death
        # signal and ready/heartbeat control semantics with a local process.
        code=("import ctypes,signal,sys; "
              "assert ctypes.CDLL(None).prctl(1,signal.SIGTERM,0,0,0)==0; "
              "sys.stdin.readline(); print('ready',flush=True); "
              "exec('for line in sys.stdin:\\n print(line.strip(),flush=True)')")
        def spawn(_argv,**kw):
            p=real_popen([sys.executable,'-u','-c',code],**kw)
            children.append(p)
            return p
        result=[]
        with patch('subprocess.Popen',side_effect=spawn),patch('pathlib.Path.is_file',return_value=True),patch.dict(os.environ,{'HOME':'/tmp','XDG_RUNTIME_DIR':'/tmp'}):
            t=threading.Thread(target=lambda: result.append(audio.start(s.sequence,{'video':'https://fixture.googlevideo.com/local-only','audio':None})))
            t.start();t.join(10)
            self.assertFalse(t.is_alive())
            self.assertEqual(result,[True])
        p=children[0]
        time.sleep(.25)
        self.assertIsNone(p.poll(),'decoder died when playback request ended')
        self.assertEqual(audio.tick(s,{'sequence':s.sequence,'serial':1,'ms':100,'playing':True}),{})
        import select
        self.assertTrue(select.select([p.stdout],[],[],2)[0])
        self.assertIn(b'0.100 1 100 ',p.stdout.readline())
        audio.shutdown()
        self.assertIsNotNone(p.poll())
        self.assertFalse(audio.start(s.sequence,{'video':'https://fixture.googlevideo.com/local-only'}))

    def test_real_playback_endpoint_then_heartbeat(self):
        import json, queue, select
        from http.server import ThreadingHTTPServer
        from urllib.request import urlopen, Request
        from preview import serve
        servers=queue.Queue()
        class TestServer(ThreadingHTTPServer):
            def serve_forever(self,*a,**kw):
                servers.put(self)
                super().serve_forever(*a,**kw)
        children=[]
        real_popen=subprocess.Popen
        code=("import ctypes,signal,sys; "
              "assert ctypes.CDLL(None).prctl(1,signal.SIGTERM,0,0,0)==0; "
              "sys.stdin.readline(); print('ready',flush=True); "
              "exec('for line in sys.stdin:\\n print(line.strip(),flush=True)')")
        def spawn(_argv,**kw):
            p=real_popen([sys.executable,'-u','-c',code],**kw)
            children.append(p)
            return p
        with patch('preview.ThreadingHTTPServer',TestServer),patch('preview.resolve_playback',side_effect=[None,{'video':'https://fixture.googlevideo.com/local-only','audio':None}]) as resolver,patch('preview.PublicMetadata.available',return_value=False),patch.dict(os.environ,{'HOME':'/tmp','XDG_RUNTIME_DIR':'/tmp'}):
            t=threading.Thread(target=serve,args=(0,False,'standalone','none'))
            t.start()
            srv=servers.get(timeout=3)
            base=f'http://127.0.0.1:{srv.server_port}'
            def post(action,value):
                req=Request(base+'/api/action',data=json.dumps({'action':action,'value':value}).encode(),headers={'Origin':base,'Content-Type':'application/json'},method='POST')
                with urlopen(req,timeout=3) as response:return json.load(response)
            try:
                loaded=post('load','abcdefghijk')
                seq=loaded['sequence']
                with patch('subprocess.Popen',side_effect=spawn),patch('pathlib.Path.is_file',return_value=True):
                    req=Request(base+'/api/playback?sequence='+str(seq),headers={'X-Tube-Playback':'1','Origin':base})
                    with urlopen(req,timeout=4) as response:self.assertTrue(json.load(response)['native'])
                self.assertEqual(resolver.call_count,2)
                time.sleep(.25)
                self.assertIsNone(children[0].poll())
                self.assertEqual(post('sound',{'sequence':seq,'serial':1,'ms':100,'playing':True}),{})
                p=children[0]
                self.assertTrue(select.select([p.stdout],[],[],2)[0])
                self.assertIn(b'0.100 1 100 ',p.stdout.readline())
            finally:
                srv.shutdown();t.join(5)
                self.assertFalse(t.is_alive())
        self.assertIsNotNone(children[0].poll())

if __name__=='__main__': unittest.main()
