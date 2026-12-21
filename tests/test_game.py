"""Small synthetic fixtures for the read-only inventory."""
from pathlib import Path
import hashlib
import struct
import tempfile
import unittest

from tools.check_game import field, inspect, patch_header, TITLE


class Inventory(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        folder = self.root/'NFSPS'
        folder.mkdir()
        data = bytearray(328)
        struct.pack_into('>I', data, 16, 64)
        data[:4] = b'XEX2'
        struct.pack_into('>7I', data, 20, 1, 0x40006, 32, 99, 16, 16, TITLE)
        (folder/'default.xex').write_bytes(data)
        self.path = self.root/'sample/Cache/TU_test'
        self.path.parent.mkdir(parents=True)
        self.tu = bytearray(0x4000)
        self.tu[:4] = b'PIRS'
        struct.pack_into('>II', self.tu, 0x340, 4096, 0xb0000)
        struct.pack_into('>4I', self.tu, 0x354, 99, 16, 16, TITLE)
        self.tu[0x37b:0x37d] = b'\1\1'
        self.tu[0x2000:0x200c] = b'default.xexp'
        self.tu[0x2028] = 12
        self.tu[0x202f] = 1
        self.tu[0x3000:0x3004] = b'XEX2'
        struct.pack_into('>6I', self.tu, 0x3014, 1, 0x5ff, 32, 32, 528, 16)
        self.tu[0x302c:0x3040] = hashlib.sha1(bytes(256)).digest()

    def test_pair_is_not_nx(self):
        self.path.write_bytes(self.tu)
        result = inspect(self.root)
        self.assertTrue(result['updates'][0]['metadata_match'])
        self.assertEqual(result['updates'][0]['target'], '00000210')
        self.assertTrue(result['updates'][0]['source_digest_match'])
        self.assertFalse(result['nx_pair'])

    def test_digest_mismatch(self):
        self.tu[0x302c] ^= 1
        self.path.write_bytes(self.tu)
        self.assertFalse(inspect(self.root)['updates'][0]['source_digest_match'])

    def test_other_media(self):
        self.tu[0x357] = 12
        self.path.write_bytes(self.tu)
        self.assertFalse(inspect(self.root)['updates'][0]['metadata_match'])

    def test_other_source(self):
        self.tu[0x302b] = 17
        self.path.write_bytes(self.tu)
        self.assertFalse(inspect(self.root)['updates'][0]['metadata_match'])

    def test_bad_headers(self):
        with self.assertRaises(ValueError):
            field(b'wrong', 0x40006)
        with self.assertRaises(ValueError):
            patch_header(self.tu[:0x3004+20])

    def test_no_update(self):
        self.assertEqual(inspect(self.root)['updates'], [])
