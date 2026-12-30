import unittest

from tools.ru_fps import report
from tools.ru_waits import patch


class PerfTest(unittest.TestCase):
    def test_duplicates_and_stall(self):
        r = report([100000000, 0, 100000000, 120000000])
        self.assertEqual(r["intervals"], 2)
        self.assertEqual(r["over_67ms"], 1)
        self.assertEqual(r["p95_ms"], 100)
        self.assertAlmostEqual(r["fps"], 2 / .12)

    def test_no_frames(self):
        with self.assertRaises(ValueError):
            report([1, 1])

    def test_wait_only_on_retry(self):
        for label in ("loc_8225D3F4", "loc_8225D530"):
            source = f"{label}:\nif (ctx.cr6.eq) goto {label};"
            self.assertIn(f"if (ctx.cr6.eq) {{ usleep(50); goto {label}; }}", patch(source))
            with self.assertRaises(ValueError):
                patch(source.replace("eq", "lt"))

    def test_ring_wait_before_spin(self):
        loop = "loc_%s:\nx;\ngoto loc_%s;\nREX_LOAD_U32(ctx.r29.u32 + 10896);\n"
        for label in ("8288DD64", "8288DA84"):
            text = patch("\n" + loop % (label, label))
            self.assertEqual(text.count("ru_ring_wait(seen);"), 1)
            self.assertLess(text.index("ru_ring_wait(seen);"), text.index(f"loc_{label}:"))
        self.assertNotIn("ru_ring_wait(seen);", patch("\nloc_8288DA84:\nx;\n"))

    def test_device_lost_still_running(self):
        from tools.ru_fps import session_report

        r = session_report([(1, [1, 2]), (2, [1, 2]), (3, []), (4, [])])
        self.assertEqual(r["intervals"], 1)
        self.assertEqual(r["trailing_stale_polls"], 3)
        self.assertEqual(r["longest_stale_polls"], 3)
        self.assertEqual(r["poll_span_s"], 3)
        self.assertEqual(session_report([(1, [])])["intervals"], 0)
