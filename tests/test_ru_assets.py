"""Private-data checks are optional on clean checkouts."""

import json
from pathlib import Path
import struct
import unittest
from tools.inspect_car_fx import key

folder = Path("private/ctsv/lod-a")


class RUAssets(unittest.TestCase):
    def test_paint_keys(self):
        self.assertEqual(key("GLOSS_L1_COLOR17"), 0xB8BCBE09)
        self.assertEqual(key("SWATCH_COLOR17"), 0x1D90DA6F)
        self.assertEqual(key("METPAINTSILVER"), 0x93C0EAF6)

    @unittest.skipUnless((folder / "fx.json").exists(), "no private RU data")
    def test_pairs_and_geometry(self):
        fx = json.loads((folder / "fx.json").read_text())
        self.assertEqual(fx["physical"], {"unique": 504, "unmatched": 6})
        self.assertEqual(
            {
                (v["vs"]["record"][0], v["ps"]["record"][0])
                for v in fx["pairs"].values()
            },
            {(118, 230), (251, 34), (313, 20), (43, 289), (479, 63), (329, 312)},
        )
        b = (folder / "car.bin").read_bytes()
        offset = 5004 + 1280 * 720 * 4 + 6680
        vertices, indices = struct.unpack_from("<II", b, offset)
        self.assertEqual((vertices, indices), (28848, 69963))
        offset += 8 + vertices * 20 + indices * 4
        self.assertEqual(b[offset : offset + 4], b"GPU2")
        self.assertEqual(len(b), offset + 4 + vertices * 16 + 200)
        flags = {int(row[3]) for row in struct.iter_unpack("<4f", b[offset + 4 : -200])}
        self.assertTrue({0, 1, 2, 4, 8, 12, 16} <= flags)
        values = struct.unpack_from("<50f", b, len(b) - 200)
        self.assertEqual(list(values[:14]), fx["presets"]["METPAINTSILVER"]["diffuse"])
