"""Insert short waits into the two RU TU2 frame synchronization loops."""
import sys
from pathlib import Path


def patch(source):
    for label in ("loc_8225D3F4", "loc_8225D530"):
        if label + ":" not in source:
            continue
        branch = f"if (ctx.cr6.eq) goto {label};"
        if source.count(branch) != 1:
            raise ValueError(f"Unexpected RU wait loop: {branch}")
        source = source.replace(branch, f"if (ctx.cr6.eq) {{ usleep(50); goto {label}; }}")
    return "#include <unistd.h>\n" + source


if __name__ == "__main__":
    Path(sys.argv[2]).write_text(patch(Path(sys.argv[1]).read_text()))
