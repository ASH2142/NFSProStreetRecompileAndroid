"""Produce a shareable boot summary without device paths or private files."""

import json
import re
from pathlib import Path


def summarize(trace, logcat, exports):
    called = set(re.findall(r"^RU import (\w+)$", trace, re.M))
    declarations = exports["declarations"]
    if called.difference(*declarations.values()):
        raise ValueError("unexpected import in trace")
    status = re.findall(r"^RU process status (\d+)$", trace, re.M)
    return {
        "setup_ok": "RU setup 00000000" in trace,
        "load_ok": "RU load 00000000" in trace,
        "xstart": "RU enter xstart 82A8A470" in trace,
        "dac": "RU enter DAC 82191C40" in trace,
        "observation_complete": "RU end of observation entered=1" in trace,
        "status": int(status[-1]) if status else None,
        "distinct_imports": len(called),
        "stub_calls": sorted(called.intersection(declarations["REX_EXPORT_STUB"])),
        "unregistered": sorted(
            set(re.findall(r"unregistered function at guest address (0x\w+)", logcat))
        ),
        "faults": sorted(
            set(
                re.findall(
                    r"Unhandled guest access violation: (\w+ of guest 0x\w+)", logcat
                )
            )
        ),
        "video": re.findall(
            r"^RU (?:video callback|ring|writeback|vblank) .+$", trace, re.M
        ),
        "calls": {
            name: int(n)
            for name, n in sorted(re.findall(r"^RU count (\w+) (\d+)$", trace, re.M))
        },
        "imports": sorted(called),
    }


if __name__ == "__main__":
    root = Path("build/boot")
    print(
        json.dumps(
            summarize(
                (root / "device.log").read_text(errors="replace"),
                (root / "logcat.log").read_text(errors="replace"),
                json.loads(Path("docs/ru-exports.json").read_text()),
            ),
            indent=2,
        )
    )
