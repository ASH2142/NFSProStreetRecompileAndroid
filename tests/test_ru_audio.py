import unittest
from tools.ru_audio import parse_track, sdl_counts


class AudioDiagnostics(unittest.TestCase):
    def test_active_track(self):
        row = ("96 yes 2077 401 84 A 0x000 00000005 00000003 48000 3 1 2 "
               "-49 0 0 0 000B8740 1924 1574 A 960 0 91.35 t")
        self.assertEqual(parse_track(row, 2077), {
            "track": 96, "rate": 48000, "capacity": 1924, "ready": 1574,
            "underruns": 960,
        })
        self.assertIsNone(parse_track(row, 207))
        self.assertIsNone(parse_track(row.replace("yes", "no"), 2077))
        self.assertIsNone(parse_track("96 yes 2077", 2077))

    def test_missing_game_audio(self):
        line = "20:31:05.698 I [audio] SDL en 10 s: 1872 tramas con datos y 11 de silencio"
        self.assertEqual(sdl_counts(line), [
            {"time": "20:31:05.698", "data": 1872, "missing": 11}
        ])
