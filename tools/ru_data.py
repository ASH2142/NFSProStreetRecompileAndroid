"""Generate a local file index. Only names, sizes and selected hashes enter the APK."""
from pathlib import Path
import hashlib
import json

base = Path("private/711A72AA")


def files():
    yield "game/default.xex", base / "game_root/default.xex"
    yield "shaders/nfsps_shaders.nfsp", base / "shaders/ru-compact.nfsp"
    for name in ("50BOOST.BIN", "NAMES.HOO", "ZDIR.BIN"):
        yield "update/" + name, base / "update" / name
    for folder in ("NFS", "Movies"):
        directory = base / "game_root" / folder
        entries = sorted(p for p in directory.iterdir() if p.is_file() and not p.name.startswith("."))
        if not entries:
            raise ValueError(f"Empty directory: {directory}")
        for path in entries:
            yield f"game/{folder}/{path.name}", path


def generate():
    names, sizes, hashes = [], [], []
    for name, path in files():
        size = path.stat().st_size
        if not size:
            raise ValueError(f"Empty file: {path}")
        names.append(json.dumps(name))
        sizes.append(f"{size}L")
        hashes.append(json.dumps(hashlib.sha256(path.read_bytes()).hexdigest())
                      if name.endswith((".xex", ".nfsp")) else "null")
    return f"""package dev.ash.ruboot;
final class GameFiles {{
    static final String[] names = {{{', '.join(names)}}};
    static final long[] sizes = {{{', '.join(sizes)}}};
    static final String[] hashes = {{{', '.join(hashes)}}};
}}
"""


if __name__ == "__main__":
    print(generate())
