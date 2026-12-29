import unittest
from unittest.mock import patch
from metadata_public import game_lite, java_run, java_slot

class GameLite(unittest.TestCase):
    def test_board_modes(self):
        with patch('pathlib.Path.read_text',return_value='rgds-plus'):
            self.assertTrue(game_lite('in-game'))
            self.assertFalse(game_lite('standalone'))
        with patch('pathlib.Path.read_text',return_value='rgds'):
            self.assertFalse(game_lite('in-game'))

    def test_heap_and_serialization(self):
        args=['java','-Xmx96m','Main']
        with patch('metadata_public.subprocess.run',side_effect=lambda cmd:(java_slot.locked(),cmd)) as run:
            locked,cmd=java_run(args,True)
            self.assertTrue(locked)
            self.assertIn('-Xmx64m',cmd)
            self.assertIn('-Dtube.lite=true',cmd)
            self.assertEqual(java_run(args,False),(False,args))
