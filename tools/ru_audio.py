"""RP5 AudioFlinger route and starvation diagnostics. No PCM capture."""
import argparse
import json
import re
import subprocess
import time


def parse_track(line, pid):
    """Match only the active track in the RP5 AudioFlinger table."""
    fields = line.split()
    try:
        index = fields.index("yes")
        if index < 1 or fields[index + 1] != str(pid):
            return None
        return dict(track=int(fields[index-1]), rate=int(fields[index+8]),
                    capacity=int(fields[index+17]), ready=int(fields[index+18]),
                    underruns=int(fields[index+20]))
    except (ValueError, IndexError):
        return None


def sdl_counts(log):
    return [dict(time=t, data=int(d), missing=int(m)) for t, d, m in re.findall(
        r"(\d\d:\d\d:\d\d\.\d+) [^\n]*?SDL en 10 s: (\d+) tramas con datos y (\d+) de silencio", log
    )]


def shell(cmd):
    return subprocess.check_output(["adb", "shell", cmd], text=True).strip()


def monitor(seconds, launcher=False):
    package = "dev.ash.prostreet.launcher" if launcher else "dev.ash.prostreet.personal"
    pid = int(shell("pidof " + package))
    end = time.monotonic() + seconds
    while time.monotonic() < end and shell("pidof " + package) == str(pid):
        stamp = shell("date +%T")
        route = shell("dumpsys audio | grep -A7 'STREAM_MUSIC:' | grep Devices: | head -1")
        lines = shell(f"dumpsys media.audio_flinger | grep -E 'yes +{pid} +' || true")
        tracks = [t for line in lines.splitlines() if (t := parse_track(line, pid))]
        print(json.dumps(dict(time=stamp, route=route, tracks=tracks)), flush=True)
        time.sleep(2)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("seconds", type=int)
    parser.add_argument("--launcher", action="store_true", help="monitor external-module launcher")
    args = parser.parse_args()
    monitor(args.seconds, args.launcher)
