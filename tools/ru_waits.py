"""Insert short waits into the two TU2 frame synchronization loops."""
import re
import sys
from pathlib import Path


def patch(source):
    for label in ("loc_8225D3F4", "loc_8225D530"):
        if label + ":" not in source:
            continue
        # The US code keeps condition registers in locals.
        branch = re.compile(rf"if \(((?:ctx\.)?cr6\.eq)\) goto {label};")
        source, count = branch.subn(rf"if (\1) {{ usleep(50); goto {label}; }}", source)
        if count != 1:
            raise ValueError(f"Unexpected wait loop: {label}")
    return "#include <unistd.h>\n" + source


if __name__ == "__main__":
    Path(sys.argv[2]).write_text(patch(Path(sys.argv[1]).read_text()))
