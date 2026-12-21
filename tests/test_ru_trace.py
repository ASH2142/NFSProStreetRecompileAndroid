import unittest

from tools.ru_trace import summarize


class TestTrace(unittest.TestCase):
    exports = {"declarations": {"REX_EXPORT_STUB": {"__imp__Stub": "test"}}}

    def test_abort_after_entry(self):
        result = summarize(
            "RU enter xstart 82A8A470\nRU import __imp__Stub\n"
            "RU import __imp__Stub\nRU process status 134\n",
            "Call to invalid or unregistered function at guest address 0x82191C40",
            self.exports,
        )
        self.assertTrue(result["xstart"])
        self.assertFalse(result["observation_complete"])
        self.assertEqual(result["status"], 134)
        self.assertEqual(result["stub_calls"], ["__imp__Stub"])
        self.assertEqual(result["unregistered"], ["0x82191C40"])

    def test_setup_only(self):
        result = summarize("RU setup 00000000\n", "", self.exports)
        self.assertTrue(result["setup_ok"])
        self.assertFalse(result["xstart"])
        self.assertIsNone(result["status"])

    def test_unknown(self):
        with self.assertRaises(ValueError):
            summarize("RU import __imp__Missing\n", "", self.exports)
