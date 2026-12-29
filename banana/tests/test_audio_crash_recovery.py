"""Exercise local decoder crash/reconnect without fetching any media."""
import os, signal, subprocess, sys, time, unittest
from unittest.mock import patch
from preview import DirectAudio
from session import Session

@unittest.skipUnless(sys.platform=='linux','Linux signal semantics')
class AudioCrashRecovery(unittest.TestCase):
    def setUp(self):
        self.audio=DirectAudio()
        self.addCleanup(self.audio.shutdown)
        self.session=Session();self.session.configure('in-game','single')
        self.session.action('open');self.session.action('load','abcdefghijk')
        self.source={'video':'https://fixture.googlevideo.com/local-only','audio':None}
        self.processes=[]
        self.serial=0
        real=subprocess.Popen
        def spawn(_args,**kw):
            code=("import ctypes,signal,sys; signal.signal(signal.SIGPIPE, signal.SIG_DFL); assert ctypes.CDLL(None).prctl(1,signal.SIGTERM,0,0,0)==0; "
                  "sys.stdin.readline(); print('ready',flush=True); "
                  "exec('for line in sys.stdin:\\n print(line.strip(),flush=True)')")
            p=real([sys.executable,'-u','-c',code],**kw)
            self.processes.append(p);return p
        for p in (patch('subprocess.Popen',side_effect=spawn),patch('pathlib.Path.is_file',return_value=True),
                  patch.dict(os.environ,{'HOME':'/tmp','XDG_RUNTIME_DIR':'/tmp'})):
            p.start();self.addCleanup(p.stop)
        self.assertTrue(self.audio.start(self.session.sequence,self.source))

    def tick(self,playing=True,ms=9000):
        self.serial+=1
        return self.audio.tick(self.session,{'sequence':self.session.sequence,'serial':self.serial,'ms':ms,'playing':playing})

    def die(self,sig=signal.SIGSEGV):
        p=self.processes[-1];p.send_signal(sig);self.assertEqual(p.wait(timeout=3),-sig)

    def test_recovers_once_same_position_and_no_game_restart(self):
        self.die()
        self.assertEqual(self.tick(),{'audio_recovering':True})
        for _ in range(100):
            if not self.audio.recovering:break
            time.sleep(.025)
        self.assertFalse(self.audio.recovering)
        self.assertEqual(len(self.processes),2)
        self.assertEqual(self.tick(ms=9800),{})
        import select
        p=self.processes[-1]
        self.assertTrue(select.select([p.stdout],[],[],2)[0])
        self.assertIn(b'9.800 1 100 ',p.stdout.readline())
        self.die()
        self.assertEqual(self.tick(),{'audio_error':-11})
        self.assertEqual(len(self.processes),2)

    def test_broken_pipe_and_later_crash(self):
        for sig in (signal.SIGPIPE,signal.SIGSEGV):
            self.die(sig)
            self.assertEqual(self.tick(),{'audio_recovering':True})
            for _ in range(100):
                if not self.audio.recovering:break
                time.sleep(.025)
            self.assertFalse(self.audio.recovering)
            self.audio.restarted-=31
            self.assertEqual(self.tick(ms=41000),{})
        self.assertEqual(len(self.processes),3)

    def test_explicit_noncrash_failure_not_retried(self):
        self.die(signal.SIGTERM)
        self.assertEqual(self.tick(),{'audio_error':-15})
        self.assertEqual(len(self.processes),1)

    def test_menu_pause_does_not_restart(self):
        self.session.menu_suspend(True);self.die()
        self.assertEqual(self.tick(),{})
        self.assertEqual(len(self.processes),1)
        self.session.menu_suspend(False)
        self.assertEqual(self.tick(),{'audio_recovering':True})
        for _ in range(100):
            if not self.audio.recovering:break
            time.sleep(.025)
        self.assertFalse(self.audio.recovering)

    def test_existing_access_error_no_retry(self):
        # Native open/decode errors are not local signals and must not retry.
        p=self.processes[0];p.terminate();p.wait(timeout=2)
        p.returncode=4
        self.assertEqual(self.tick(),{'audio_error':4})
        self.assertEqual(len(self.processes),1)

    def test_selection_change_cancels_inflight_recovery(self):
        import threading
        entered=threading.Event();release=threading.Event()
        old=self.audio._launch
        def delayed(*args):
            entered.set();release.wait(3);return old(*args)
        self.die()
        with patch.object(self.audio,'_launch',side_effect=delayed):
            self.assertEqual(self.tick(),{'audio_recovering':True})
            self.assertTrue(entered.wait(2))
            self.session.action('stop');self.audio.sync_session(self.session)
            release.set()
            time.sleep(.2)
            self.assertEqual(len(self.processes),1)
            self.assertIsNone(self.audio.worker)
            self.assertFalse(self.audio.recovering)

if __name__=='__main__':unittest.main()
