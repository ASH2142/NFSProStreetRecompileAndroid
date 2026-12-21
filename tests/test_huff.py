"""Small synthetic HUFF streams without any game assets."""

import struct
import unittest
from tools.huff import decode


def stream(payload, size):
    # Two one-bit symbols 0 and 1, with 1 as the escape.
    bits = "110100100" + payload
    packed = int(bits.ljust((len(bits) + 7) // 8 * 8, "0"), 2).to_bytes(
        (len(bits) + 7) // 8, "big"
    )
    body = b"\x30\xfb" + size.to_bytes(3, "big") + b"\x01" + packed
    return struct.pack("<4sIII", b"HUFF", 0x1001, size, len(body)) + body


class HuffTests(unittest.TestCase):
    def test_literal_run_and_raw(self):
        self.assertEqual(
            decode(stream("0" + "1110" + "11000" + "01000001", 4)), b"\0\0\0A"
        )

    def test_invalid_run(self):
        for bits in ("1110", "01111"):
            with self.assertRaises(ValueError):
                decode(stream(bits, 2))

    def test_end_and_truncation(self):
        for b in (stream("11001", 1), stream("0", 1)[:-1], b"HUFF"):
            with self.assertRaises(ValueError):
                decode(b)
