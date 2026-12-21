"""Summarize a single APK run without publishing game files or driver paths."""

import json
import re
from pathlib import Path


def reflection_intervals(log):
    """Match complete 256x256 RGBA8 reflection cubes to the game's actual fetch."""
    base = None
    samples = []
    for line in log.splitlines():
        fetch = re.search(r"C3: cubo ([0-9A-F]{8}) 256x256 con sus caras", line)
        if fetch:
            base = int(fetch[1], 16)
        if base is None or "C2 caras resueltas" not in line:
            continue
        rows = re.findall(
            r"([0-9A-F]{8}) 256x256: (\d+) copias, (\d+) con dibujos [^;]*? (\d+) lecturas",
            line,
        )
        faces = {int(addr, 16): (int(draws), int(reads))
                 for addr, _, draws, reads in rows}
        keys = [base + i * 256 * 256 * 4 for i in range(6)]
        if all(k in faces and faces[k][1] for k in keys):
            samples.append({"base": f"{base:08X}",
                            "drawn": [faces[k][0] for k in keys],
                            "reads": [faces[k][1] for k in keys]})
    return samples


def summarize(trace, log):
    events = {}
    for kind, n in re.findall(r"^RU PM4 (\w+) (\d+)$", trace, re.M):
        events[kind] = max(events.get(kind, 0), int(n))
    images = re.findall(r"^RU captured (\d+) (\d+)x(\d+)$", trace, re.M)
    return {
        "device": re.findall(r"Vulkan device '([^']+)': API ([\d.]+)", log),
        "deferred_fence_samples": [
            {"deferred": int(count), "submit": int(submit)}
            for count, submit in re.findall(
                r"^RU deferred fences (\d+) at submit (\d+)$", trace, re.M
            )
        ],
        "submit_errors": [
            {"stage": stage, "result": int(result), "batch": int(batch)}
            for stage, result, batch in re.findall(
                r"^RU Vulkan (scene|output) submit result=(-?\d+) batch=(\d+)$", trace, re.M
            )
        ],
        "reflection_intervals": reflection_intervals(log),
        "shaders": re.findall(r"biblioteca con (\d+) shaders", log),
        "surface": re.findall(r"^RU Surface (\d+x\d+)$", trace, re.M),
        "swapchains": re.findall(r"VulkanPresenter: Created ([^\n]+)", log),
        "vp6_intervals": re.findall(
            r"\[vp6\] (\d+\.\d+) s: (\d+) frames with FFmpeg", log
        ),
        "buttons": re.findall(r"^RU pad ([0-9a-f]+)$", trace, re.M),
        "xstart": "RU enter xstart" in trace,
        "pm4_lower_bounds": events,
        "swaps": [int(n) for n in re.findall(r"^RU swaps (\d+)$", trace, re.M)],
        "readbacks": len(images),
        "uniform_samples": re.findall(r"^RU uniform (\d+) rgb=([0-9,]+)$", trace, re.M),
        "last_capture": images[-1] if images else None,
        "completed": "RU end of observation entered=1" in trace,
        "faults": sorted(set(re.findall(r"(?:guest address|of guest) (0x\w+)", log))),
    }


if __name__ == "__main__":
    root = Path("build/boot")
    print(
        json.dumps(
            summarize(
                *(
                    (root / f"{name}.log").read_text(errors="replace")
                    for name in ("device", "logcat")
                )
            ),
            indent=2,
        )
    )
