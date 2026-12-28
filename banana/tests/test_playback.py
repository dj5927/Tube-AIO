import subprocess
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from preview import resolve_playback


class TestPlayback(unittest.TestCase):
    def source(self, *urls):
        with patch('subprocess.run') as run:
            run.return_value.stdout = ('\n'.join(urls)+'\n').encode()
            value = resolve_playback('abcdefghijk','in-game')
            args = run.call_args.args[0]
            self.assertEqual(args[-3:], ['PlaybackSource','abcdefghijk','in-game'])
            self.assertIn('-XX:ActiveProcessorCount=1', args)
            return value

    def test_combined_and_separate(self):
        video='https://v.googlevideo.com/video'
        audio='https://a.googlevideo.com/audio'
        self.assertEqual(self.source(video),dict(video=video,audio=None))
        self.assertEqual(self.source(video,audio),dict(video=video,audio=audio))

    def test_reject_invalid_sources(self):
        v='https://v.googlevideo.com/video'
        for urls in [(), (v,v,v),('http://v.googlevideo.com/v',),
                     (v,'https://v.googlevideo.com.evil.example/a'),
                     ('https://user@v.googlevideo.com/v',),('https://v.googlevideo.com:444/v',)]:
            self.assertIsNone(self.source(*urls))

    def test_timeout(self):
        with patch('subprocess.run',side_effect=subprocess.TimeoutExpired('java',32)):
            self.assertIsNone(resolve_playback('abcdefghijk','standalone'))
