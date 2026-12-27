import tempfile
import unittest
from pathlib import Path
from session import Session
from library_store import LibraryStore

A="qaAlbum0001"
B="qaAlbum0002"
C="qaAlbum0003"

def add(s,key,name="테스트 앨범"):
    s.action("tab","music")
    s.action("load",{"url":key,"title":"QA "+key,"kind":"music"})
    s.action("album_add",{"id":key,"name":name})

def state(s,code):
    s.action("player_event",{"sequence":s.sequence,"event":"state","code":code})

class MusicLibraryTests(unittest.TestCase):
    def test_one_song_repeat_and_stop(self):
        s=Session();add(s,A)
        s.action("album_play",{"name":"테스트 앨범"})
        for _ in range(2):
            s.action("repeat");before=s.sequence;state(s,0)
            self.assertEqual(s.selected,A);self.assertGreater(s.sequence,before)
        s.action("repeat");before=s.sequence;state(s,0)
        self.assertEqual(s.sequence,before)
        s.action("stop");self.assertFalse(s.selected)
        s.action("load",{"url":A,"kind":"music"});self.assertGreater(s.sequence,before)
    def test_queue_and_refusal(self):
        s=Session()
        for k in (A,B,C):add(s,k)
        s.action("album_play",{"name":"테스트 앨범"});seq=s.sequence
        s.action("player_event",{"sequence":seq,"event":"error","code":101})
        self.assertEqual(s.selected,B);self.assertIn(A,s.refused)
        s.action("player_event",{"sequence":seq,"event":"state","code":0});self.assertEqual(s.selected,B)
        s.action("player_event",{"sequence":s.sequence,"event":"error","code":150});self.assertEqual(s.selected,C)
        s.action("repeat")
        seq=s.sequence;s.action("player_event",{"sequence":seq,"event":"error","code":100})
        self.assertEqual(s.sequence,seq);self.assertEqual(s.selected,C)
        s.action("repeat");state(s,0);self.assertEqual(s.sequence,seq)
        with self.assertRaises(ValueError):s.action("transport",{"op":"play"})
        s.action("stop");s.action("load",{"url":A,"kind":"music"});self.assertNotIn(A,s.refused)
        self.assertEqual(s.selected,A)
    def test_library_roundtrip_and_unknown_counts(self):
        s=Session();add(s,A);add(s,B)
        s.action("load",{"url":C,"kind":"shorts","views":15000})
        self.assertIsNone(s.tracks[A]["views"]);self.assertEqual(s.tracks[C]["views"],15000)
        s.action("load",{"url":A,"kind":"video"});self.assertEqual(s.tracks[A]["kind"],"music")
        s.action("save",A);s.action("like",A);s.action("lyrics",{"id":A,"text":"[00:01.00] QA original"})
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/"library.json";store=LibraryStore(p);store.save(s)
            new=Session();LibraryStore(p).load(new)
            self.assertEqual(new.library(),s.library());self.assertFalse(new.selected)
            self.assertEqual(new.sequence,0)
    def test_poll_delta(self):
        s=Session();add(s,A);old=s.library_revision
        s.action("player_event",{"sequence":s.sequence,"event":"position","position":5,"duration":125})
        delta=s.snapshot(old)
        self.assertEqual(delta["library_revision"],old);self.assertNotIn("tracks",delta)
        self.assertEqual(delta["position"],5)
        s.action("like",A)
        self.assertIn("tracks",s.snapshot(old));self.assertGreater(s.library_revision,old)
    def test_focus_and_ownership(self):
        s=Session();s.configure("in-game","single");s.action("open");add(s,A)
        s.action("focus",True);self.assertEqual(s.video_panel,"lower")
        self.assertTrue(s.input_policy["pad_to_game"])
        s.configure("in-game","dual")
        self.assertIsNone(s.video_panel);self.assertFalse(s.focus);self.assertFalse(s.queue)
        with self.assertRaises(ValueError):s.action("album_play",{"name":"테스트 앨범"})
    def test_shuffle_and_explicit_track(self):
        s=Session()
        for k in (A,B,C):add(s,k)
        s.action("album_play",{"name":"테스트 앨범","id":B})
        s.action("shuffle");self.assertEqual(s.selected,B);self.assertEqual(set(s.queue),{A,B,C})
        s.action("shuffle");self.assertEqual(s.queue,[A,B,C]);self.assertEqual(s.queue_index,1)
        s.action("skip",1);self.assertEqual(s.selected,C);s.action("skip",-1);self.assertEqual(s.selected,B)
        s.action("transport",{"op":"seek","value":10})
        self.assertEqual(s.transport["sequence"],s.sequence)
        self.assertEqual(s.transport["value"],10)

if __name__=="__main__":unittest.main()
