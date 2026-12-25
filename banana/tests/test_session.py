import unittest
from session import Session, video_id

class TestSession(unittest.TestCase):
    def test_urls(self):
        for url in ('AbcdefG1234','https://youtu.be/AbcdefG1234?t=3','https://www.youtube.com/watch?v=AbcdefG1234','https://m.youtube.com/shorts/AbcdefG1234'):
            self.assertEqual(video_id(url),'AbcdefG1234')
        for url in ('http://youtube.com/watch?v=AbcdefG1234','https://youtube.com.evil/watch?v=AbcdefG1234','https://user@youtube.com/watch?v=AbcdefG1234','https://youtube.com:444/watch?v=AbcdefG1234','https://youtube.com/shorts/','file:///tmp/a'):
            with self.assertRaises(ValueError): video_id(url)
    def test_modes(self):
        s=Session();self.assertEqual(s.video_panel,'top');s.action('load','AbcdefG1234');seq=s.sequence
        s.configure('in-game','single');self.assertIsNone(s.video_panel);self.assertFalse(s.selected);self.assertGreater(s.sequence,seq)
        s.action('open');self.assertEqual(s.video_panel,'lower');self.assertTrue(s.input_policy['pad_to_game']);s.action('load','AbcdefG1234')
        s.configure('in-game','dual');self.assertIsNone(s.video_panel);self.assertFalse(s.available)
        with self.assertRaises(ValueError):s.action('open')
        self.assertEqual(s.gains,{'game':100,'video':0});s.configure('standalone','none');self.assertEqual(s.video_panel,'top')
    def test_mix(self):
        s=Session();s.configure('in-game','single');s.action('open');s.action('game_volume',35);s.action('video_volume',65)
        for mode,expected in [('game',{'game':35,'video':0}),('video',{'game':0,'video':65}),('both',{'game':35,'video':65})]:
            s.action('audio',mode);self.assertEqual(s.gains,expected)
        s.action('audio','video');s.action('close');self.assertEqual(s.gains,{'game':35,'video':0});self.assertFalse(s.selected)
        for v in (101,-1,'50',True):
            with self.assertRaises(ValueError):s.action('game_volume',v)
    def test_reject_host_policy(self):
        s=Session()
        with self.assertRaises(ValueError):s.action('configure', {'mode':'in-game'})
        with self.assertRaises(ValueError):s.configure('standalone','dual')
        with self.assertRaises(ValueError):s.action('audio','both')

if __name__=='__main__':unittest.main()
