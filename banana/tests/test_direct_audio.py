import unittest
from unittest.mock import Mock, patch
from threading import Lock
from preview import DirectAudio
from host_control import dispatch_host
from session import Session


class TestNativeAudioClock(unittest.TestCase):
    def setUp(self):
        self.audio=DirectAudio()
        self.s=Session();self.s.configure('in-game','single')
        self.s.action('open');self.s.action('load','abcdefghijk')
        self.audio.sequence=self.s.sequence
        self.audio.worker=Mock()
        self.audio.worker.poll.return_value=None
        self.audio.worker.stdin.fileno.return_value=123

    def heartbeat(self,n,playing=True):
        return self.audio.tick(self.s,{'sequence':self.s.sequence,
            'serial':n,'ms':1200,'playing':playing})

    @patch('os.write')
    def test_menu_owner_pause_and_resume(self,write):
        self.heartbeat(1)
        self.assertIn(b'1.200 1 100 ',write.call_args.args[1])
        self.s.action('audio','video')
        self.s.action('video_volume',35)
        # In game, actual mixer owns the slider; don't attenuate twice.
        self.heartbeat(2)
        self.assertIn(b'1.200 1 100 ',write.call_args.args[1])
        seq=self.s.sequence
        r=dispatch_host({'op':'native_suspend'},self.s,Lock(),0,102,True,self.audio.sync_session)
        self.assertTrue(r['ok'])
        self.assertIn(b'1.200 0 100 ',write.call_args.args[1])
        self.heartbeat(3)
        self.assertIn(b'1.200 0 100 ',write.call_args.args[1])
        n=write.call_count
        dispatch_host({'op':'native_resume'},self.s,Lock(),0,102,True,self.audio.sync_session)
        self.assertEqual(write.call_count,n) # no audible resume before browser is playing
        self.assertEqual(self.s.sequence,seq)
        self.heartbeat(4)
        self.assertIn(b'1.200 1 100 ',write.call_args.args[1])

    @patch('os.write')
    def test_manual_pause_and_stale_heartbeat(self,write):
        self.s.action('transport',{'op':'pause'})
        self.heartbeat(2)
        self.assertIn(b'1.200 0 100 ',write.call_args.args[1])
        n=write.call_count
        self.heartbeat(1)
        self.assertEqual(write.call_count,n)
        self.s.action('stop')
        with patch.object(self.audio,'close') as close:
            self.audio.sync_session(self.s)
            close.assert_called_once_with(wait=False,sequence=self.audio.sequence)

    @patch('os.write')
    def test_standalone_gain(self,write):
        self.s.configure('standalone','none');self.s.action('load','abcdefghijk')
        self.audio.sequence=self.s.sequence
        self.s.action('video_volume',37)
        self.heartbeat(1)
        self.assertIn(b'1.200 1 37 ',write.call_args.args[1])

    @patch('os.write',side_effect=BlockingIOError)
    def test_pipe_backpressure_not_fatal(self,write):
        self.assertEqual(self.heartbeat(1),{})


if __name__=='__main__':unittest.main()
