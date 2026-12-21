"""Summarize Horizon logcat and SurfaceFlinger latency snapshots."""
import collections
import pathlib
import re
import sys

log = pathlib.Path(sys.argv[1]).read_text()
runs = collections.defaultdict(list)
for session, frames, seconds, worst in re.findall(
        r'sample session=(\d+) frames=(\d+) seconds=([.\d]+) worstMs=([.\d]+)', log):
    runs[session].append((int(frames), float(seconds), float(worst)))
for session, samples in runs.items():
    # Ignore initialization and swapchain fill in the first interval.
    if len(samples) < 2:
        continue
    frames, seconds, peak = zip(*samples[1:])
    print(f'Session {session}: {sum(frames)} frames / {sum(seconds):.3f}s, '
          f'{sum(frames)/sum(seconds):.2f} fps, longest interval {max(peak):.2f} ms')
for path in sys.argv[2:]:
    lines = pathlib.Path(path).read_text().splitlines()
    period = int(lines[0])
    stamps = [int(x.split()[1]) for x in lines[1:] if len(x.split()) == 3]
    stamps = [x for x in stamps if 0 < x < 2**63-1]
    if len(stamps) < 2:
        raise ValueError(f'No present timestamps in {path}')
    delta = [b-a for a,b in zip(stamps, stamps[1:])]
    assert min(delta) > 0
    print(f'{path}: {len(delta)} display intervals, {len(delta)*1e9/sum(delta):.2f} fps, '
          f'longest {max(delta)/1e6:.2f} ms, >1.5 refresh periods: '
          f'{sum(d > 1.5*period for d in delta)}')
