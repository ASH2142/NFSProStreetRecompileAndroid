"""Measure new RP5 SurfaceView presentations, excluding older buffer history."""
import argparse
import json
import math
import subprocess
import time


def shell(command):
    return subprocess.check_output(["adb", "shell", command], text=True)


def sample(layer):
    rows = shell(f"dumpsys SurfaceFlinger --latency '{layer}'").splitlines()
    return {int(r.split()[1]) for r in rows if len(r.split()) == 3
            and 0 < int(r.split()[1]) < 2**63 - 1}


def report(times):
    times = sorted(set(times))
    if len(times) < 2:
        raise ValueError("Too few presentations")
    gaps = sorted((b - a) / 1e6 for a, b in zip(times, times[1:]))
    return dict(intervals=len(gaps), seconds=sum(gaps) / 1000,
                fps=1000 * len(gaps) / sum(gaps),
                p95_ms=gaps[math.ceil(.95 * len(gaps)) - 1],
                worst_ms=gaps[-1], over_67ms=sum(g > 67 for g in gaps))


def session_report(rows):
    """Include stalls at either edge that a frame-only average cannot see."""
    times = set()
    idle = longest = 0
    first = last = None
    for stamp, new in rows:
        if first is None:
            first = stamp
        last = stamp
        idle = idle + 1 if times.issuperset(new) else 0
        longest = max(longest, idle)
        times.update(new)
    summary = report(times) if len(times) >= 2 else {"intervals": 0}
    summary.update(longest_stale_polls=longest, trailing_stale_polls=idle,
                   poll_span_s=0 if last is None else last - first)
    return summary


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("seconds", type=int)
    parser.add_argument("--trace", help="Save per-poll timestamps as JSON lines")
    parser.add_argument("--launcher", action="store_true", help="monitor external-module launcher")
    args = parser.parse_args()
    package = "dev.ash.prostreet.launcher" if args.launcher else "dev.ash.prostreet.personal"
    layer, = [line for line in shell("dumpsys SurfaceFlinger --list").splitlines()
              if line.startswith("SurfaceView") and package in line and "BLAST" in line]
    last = max(sample(layer), default=0)
    rows = []
    trace = open(args.trace, "x") if args.trace else None
    try:
        for _ in range(args.seconds):
            time.sleep(1)
            new = sorted(t for t in sample(layer) if t > last)
            if new:
                last = new[-1]
            rows.append((time.monotonic(), new))
            if trace:
                print(json.dumps(rows[-1]), file=trace, flush=True)
    finally:
        if trace:
            trace.close()
    print(json.dumps(dict(**session_report(rows), timestamps_ns=[t for _, a in rows for t in a])))
