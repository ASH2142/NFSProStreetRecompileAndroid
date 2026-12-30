"""Insert short waits into the TU2 frame synchronization loops.

sub_8288DD48 (US sub_8288DA68) is one turn of the D3D wait for the GPU: it spins
and then checks whether the ring counter moved. It sleeps until the ring thread
reports progress, like sub_825A5D18 in NFSMW-Recompiled-Mobile.
"""
import re
import sys
from pathlib import Path


PRELUDE = """#include <unistd.h>
extern "C" unsigned ru_ring_seen();
extern "C" void ru_ring_wait(unsigned seen);
"""
# The counter is read after ru_ring_seen(), so no progress report is lost.
RING = """	{
		const unsigned seen = ru_ring_seen();
		if (!(REX_LOAD_U8(ctx.r29.u32 + 10941) & 2) &&
		    REX_LOAD_U32(REX_LOAD_U32(ctx.r29.u32 + 10896)) == REX_LOAD_U32(ctx.r31.u32 + 8))
			ru_ring_wait(seen);
	}
"""


def patch(source):
    for label in ("loc_8225D3F4", "loc_8225D530"):
        if label + ":" not in source:
            continue
        # The US code keeps condition registers in locals.
        branch = re.compile(rf"if \(((?:ctx\.)?cr6\.eq)\) goto {label};")
        source, count = branch.subn(rf"if (\1) {{ usleep(50); goto {label}; }}", source)
        if count != 1:
            raise ValueError(f"Unexpected wait loop: {label}")
    for label in ("loc_8288DD64:", "loc_8288DA84:"):
        if "\n" + label + "\n" not in source:
            continue
        if "REX_LOAD_U32(ctx.r29.u32 + 10896)" not in source.split("\n" + label + "\n")[1][:2500]:
            continue  # another function of the other edition
        source = source.replace("\n" + label + "\n", "\n" + RING + label + "\n")
    return PRELUDE + source


if __name__ == "__main__":
    Path(sys.argv[2]).write_text(patch(Path(sys.argv[1]).read_text()))
