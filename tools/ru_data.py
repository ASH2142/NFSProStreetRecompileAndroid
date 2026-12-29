"""Generate a local file index. Only names, sizes and selected hashes enter the APK."""
from pathlib import Path
import hashlib
import json
import os

RU, US = Path("private/711A72AA"), Path("private/23801945")
module = RU / "modules/libprostreet_ru.so"


def files(base, shaders):
    yield "game/default.xex", base / "game_root/default.xex"
    yield "shaders/nfsps_shaders.nfsp", base / "shaders" / shaders
    for name in ("50BOOST.BIN", "NAMES.HOO", "ZDIR.BIN"):
        yield "update/" + name, base / "update" / name
    for folder in ("NFS", "Movies"):
        directory = base / "game_root" / folder
        entries = sorted(p for p in directory.iterdir() if p.is_file() and not p.name.startswith("."))
        if not entries:
            raise ValueError(f"Empty directory: {directory}")
        for path in entries:
            yield f"game/{folder}/{path.name}", path


def packages():
    dlc = []
    # Both versions of the game take the same add-ons.
    found = {p.name: p for folder in ("alternativeGame", "game")
             for p in Path(folder, "45410822/00000002").glob("*")}
    for _, path in sorted(found.items()):
        if len(path.name) != 42 or not all(c in "0123456789ABCDEF" for c in path.name):
            continue
        with path.open("rb") as stream:
            header = stream.read(0x364)
            if (header[:4] not in (b"LIVE", b"PIRS", b"CON ") or
                    int.from_bytes(header[0x344:0x348], "big") != 2 or
                    header[0x360:0x364].hex() != "45410822"):
                raise ValueError(f"Wrong DLC: {path}")
            sha = hashlib.sha256(header)
            for block in iter(lambda: stream.read(1048576), b""):
                sha.update(block)
        dlc.append(json.dumps(f"{path.name}:{path.stat().st_size}:{sha.hexdigest()}"))
    return dlc


def index(base, shaders, prefix=""):
    names, sizes, hashes = [], [], []
    for name, path in files(base, shaders):
        size = path.stat().st_size
        if not size:
            raise ValueError(f"Empty file: {path}")
        names.append(json.dumps(name))
        sizes.append(f"{size}L")
        hashes.append(json.dumps(hashlib.sha256(path.read_bytes()).hexdigest())
                      if name.startswith("update/") or name.endswith((".xex", ".nfsp")) else "null")
    def field(name):
        return prefix + name.capitalize() if prefix else name
    return f"""    static final String[] {field("names")} = {{{', '.join(names)}}};
    static final long[] {field("sizes")} = {{{', '.join(sizes)}}};
    static final String[] {field("hashes")} = {{{', '.join(hashes)}}};
"""


def generate():
    # PS_ONLY_RU=1 builds without the English version.
    empty = "".join(f"    static final {t}[] us{n} = {{}};\n"
                    for t, n in (("String", "Names"), ("long", "Sizes"), ("String", "Hashes")))
    us = empty if os.environ.get("PS_ONLY_RU") else index(US, "us-compact.nfsp", "us")
    return f"""package dev.ash.ruboot;
final class GameFiles {{
    static final String[] dlc = {{{', '.join(packages())}}};
    static final long moduleSize = {module.stat().st_size}L;
    static final String moduleHash = "{hashlib.sha256(module.read_bytes()).hexdigest()}";
{index(RU, "ru-compact.nfsp")}{us}}}
"""


if __name__ == "__main__":
    print(generate())
