import json, os, socket, tempfile, unittest
from pathlib import Path
from threading import Lock
from session import Session
from host_control import HostControl, dispatch_host

class HostControlTest(unittest.TestCase):
    def test_supervisor_policy(self):
        s=Session(); lock=Lock(); uid=1000
        self.assertFalse(dispatch_host({'op':'configure','mode':'in-game','game_panels':'single'},s,lock,1001,uid)['ok'])
        self.assertTrue(dispatch_host({'op':'configure','mode':'in-game','game_panels':'single'},s,lock,uid,uid)['ok'])
        self.assertFalse(s.opened); s.action('open'); s.action('audio','video')
        self.assertEqual(dispatch_host({'op':'snapshot'},s,lock,0,uid)['state']['gains'],{'game':0,'video':100})
        self.assertTrue(dispatch_host({'op':'close'},s,lock,uid,uid)['ok']);self.assertEqual(s.gains,{'game':100,'video':0})
        self.assertTrue(dispatch_host({'op':'configure','mode':'in-game','game_panels':'dual'},s,lock,uid,uid)['ok']);self.assertFalse(s.available)
        self.assertFalse(dispatch_host({'op':'open'},s,lock,uid,uid)['ok'])
    def test_native_owner_policy(self):
        s=Session();lock=Lock();s.configure('in-game','single')
        self.assertFalse(dispatch_host({'op':'native_begin'},s,lock,1000,1000,True)['ok'])
        self.assertFalse(s.opened)
        r=dispatch_host({'op':'native_begin'},s,lock,0,1000,True)
        self.assertTrue(r['ok']);self.assertEqual(r['native'][1:],(1,100,100))
        s.action('game_volume',35);s.action('audio','video')
        self.assertEqual(dispatch_host({'op':'native_state'},s,lock,0,1000,True)['native'][1:],(1,0,100))
        s.action('load','abcdefghijk');seq=s.sequence
        s.action('player_event',{'sequence':seq,'event':'position','position':42,'duration':120})
        s.action('player_event',{'sequence':seq,'event':'state','code':1})
        self.assertFalse(dispatch_host({'op':'native_suspend'},s,lock,1000,1000,True)['ok'])
        self.assertEqual(dispatch_host({'op':'native_suspend'},s,lock,0,1000,True)['native'][1:],(1,0,0))
        self.assertEqual((s.selected,s.sequence,s.position,s.transport['op']),('abcdefghijk',seq,42,'pause'))
        self.assertFalse(s.input_policy['tube_touch'])
        # Late state updates cannot advance a paused album or erase intent.
        s.action('player_event',{'sequence':seq,'event':'state','code':0})
        self.assertEqual(dispatch_host({'op':'native_resume'},s,lock,0,1000,True)['native'][1:],(1,0,100))
        self.assertEqual((s.selected,s.sequence,s.position,s.transport['op']),('abcdefghijk',seq,42,'play'))
        s.action('player_event',{'sequence':seq,'event':'state','code':1})
        s.action('transport',{'op':'pause'})
        self.assertTrue(s.playing) # last player state may lag the pause intent
        dispatch_host({'op':'native_suspend'},s,lock,0,1000,True);dispatch_host({'op':'native_resume'},s,lock,0,1000,True)
        self.assertEqual((s.sequence,s.transport['op'],s.resume_intent),(seq,'pause',False))
        s.action('close')
        self.assertEqual(dispatch_host({'op':'native_state'},s,lock,0,1000,True)['native'][1:],(0,100,0))
        s.configure('in-game','dual')
        self.assertFalse(dispatch_host({'op':'native_begin'},s,lock,0,1000,True)['ok'])
    def test_unix_transport(self):
        with tempfile.TemporaryDirectory() as d:
            path=Path(d)/'tube.sock';s=Session()
            try:host=HostControl(path,s,Lock())
            except PermissionError as exc:self.skipTest(f'local environment denies Unix sockets: {exc}')
            def ask(req):
                with socket.socket(socket.AF_UNIX,socket.SOCK_STREAM) as sock:
                    sock.connect(str(path));sock.sendall(json.dumps(req).encode()+b'\n');return json.loads(sock.makefile('rb').readline())
            try:
                self.assertEqual(path.stat().st_mode&0o777,0o600)
                self.assertTrue(ask({'op':'configure','mode':'in-game','game_panels':'single'})['ok']);self.assertFalse(s.opened)
                s.action('open');s.action('audio','video');self.assertEqual(ask({'op':'snapshot'})['state']['gains'],{'game':0,'video':100})
                self.assertTrue(ask({'op':'close'})['ok']);self.assertEqual(s.gains,{'game':100,'video':0})
                self.assertTrue(ask({'op':'configure','mode':'in-game','game_panels':'dual'})['ok']);self.assertFalse(s.available)
                self.assertFalse(ask({'op':'configure','mode':'standalone','game_panels':'dual'})['ok'])
                self.assertFalse(ask({'op':'open'})['ok'])
            finally:host.close()
            self.assertFalse(path.exists())

if __name__=='__main__':unittest.main()
