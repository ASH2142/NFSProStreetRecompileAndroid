import unittest
from tools.ru_frame_report import summarize


class FrameTrace(unittest.TestCase):
    def test_swap_is_not_readback(self):
        report = summarize("RU PM4 SWAP 4\nRU PM4 SWAP 2\n", "")
        self.assertEqual(report["pm4_lower_bounds"]["SWAP"], 4)
        self.assertEqual(report["readbacks"], 0)
        self.assertIsNone(report["last_capture"])

    def test_capture_before_fault(self):
        report = summarize(
            "RU enter xstart 82A8A470\nRU captured 108 1280x720\n",
            "Call to invalid or unregistered function at guest address 0x82333218",
        )
        self.assertEqual(report["last_capture"], ("108", "1280", "720"))
        self.assertFalse(report["completed"])
        self.assertEqual(report["faults"], ["0x82333218"])

    def test_surface_and_video_are_independent_of_readback(self):
        report = summarize(
            "RU Surface 1920x1080\nRU pad 0010\nRU pad 0000\n",
            "VulkanPresenter: Created 1920x1080 swapchain\n"
            "[vp6] 10.0 s: 220 frames with FFmpeg (1 key)",
        )
        self.assertEqual(report["surface"], ["1920x1080"])
        self.assertEqual(report["vp6_intervals"], [("10.0", "220")])
        self.assertEqual(report["buttons"], ["0010", "0000"])
        self.assertEqual(report["readbacks"], 0)

    def test_reflection_faces_in_address_order(self):
        fetch = "C3: cubo 06BE3000 256x256 con sus caras resueltas por C2\n"
        rows = [
            f"{0x06BE3000 + 0x40000 * i:08X} 256x256: 10 copias, "
            f"{i} con dibujos (1.0 dibujos por copia), 0.1 Mpixeles, 20 lecturas"
            for i in reversed(range(6))
        ]
        line = "C2 caras resueltas: " + "; ".join(rows)
        report = summarize("", fetch + line)
        self.assertEqual(report["reflection_intervals"][0]["drawn"], list(range(6)))
        for incomplete in [line, fetch + line.split(";")[0],
                           fetch + line.replace("20 lecturas", "0 lecturas")]:
            self.assertEqual(summarize("", incomplete)["reflection_intervals"], [])

    def test_deferred_fences_and_submit_failures(self):
        report = summarize(
            "RU deferred fences 600 at submit 1645\n"
            "RU Vulkan scene submit result=-4 batch=4817\n"
            "RU Vulkan output submit result=-4 batch=4818\n", ""
        )
        self.assertEqual(report["deferred_fence_samples"], [
            {"deferred": 600, "submit": 1645}
        ])
        self.assertEqual(report["submit_errors"], [
            {"stage": "scene", "result": -4, "batch": 4817},
            {"stage": "output", "result": -4, "batch": 4818},
        ])
        self.assertEqual(summarize("", "")["deferred_fence_samples"], [])
