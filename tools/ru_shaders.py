"""Generate private four-set NFSSPV v1 libraries with the container keys of each version."""

from pathlib import Path
import hashlib, json, re, struct, sys
from xxhash import xxh3_64_intdigest as checksum


def identity(raw):
    fields = list(struct.unpack_from(">9I", raw))
    start = fields[4]
    if not (36 <= start <= fields[1] and fields[1] + fields[2] == len(raw)):
        raise ValueError("bad constant table offset")
    # Ignore only timestamp and UPDB path. Compare offsets relative to the table.
    for i in [1, 4, 5, 6]:
        if fields[i]:
            fields[i] -= start
    return tuple(fields), raw[start:]


def generate(us):
    out = Path("private/23801945" if us else "private/711A72AA") / "shaders"
    src = Path("private/711A72AA/shaders/nfsps_shaders.nfsp").read_bytes()
    if (
        hashlib.sha256(src).hexdigest()
        != "8bdf6372517c2a62fd149342c1fc9f5b10d34d0ae6b2d8ff4d484aa5d6bbc8f6"
    ):
        raise ValueError("unexpected NX package")
    index = {}
    pos = 24
    for number in range(505):
        n, w, h = struct.unpack_from("<IIQ", src, pos)
        pos += 16
        raw = src[pos : pos + n]
        pos += n + 4 * w
        ident = identity(raw)
        if ident in index:
            raise ValueError("ambiguous key")
        index[ident] = (raw, number)
    mobile = Path("build/probe.bin").read_bytes()
    pos = 0
    compiled = []
    for i in range(505):
        stage, mask, ui, n = struct.unpack_from("<4I", mobile, pos)
        pos += 16
        compiled.append(mobile[pos : pos + n])
        pos += n
    if pos != len(mobile):
        raise ValueError("probe size")
    expected = Path("build/probe.order").read_text().split()
    if expected != ["0", hashlib.sha256(mobile).hexdigest()]:
        raise ValueError("regenerate compact shader probe")
    b = (out.parent / "game_root/NFS/00GLOBAL.BIN").read_bytes()
    results = []
    miss = []
    queries = bytearray()
    for m in re.finditer(rb"\x10\x2a\x11[\x00\x01]", b):
        p = m.start()
        v, x = struct.unpack_from(">II", b, p + 4)
        if not (44 <= v and x >= 12 and v + x <= 65536):
            continue
        ru = b[p : p + v + x]
        pair = index.get(identity(ru))
        queries.extend(struct.pack("<II", p, len(ru)))
        if pair is None:
            miss.append(
                dict(
                    offset=hex(p),
                    effect=ru[44:v].split(b"\0")[0].split(b"\\")[-1].decode(),
                )
            )
            continue
        raw, i = pair
        # The NX library was made from the English version: its containers are the same bytes.
        if us and ru != raw:
            raise ValueError("unexpected build")
        if not us and (
            len(ru) - len(raw) != 12
            or b"08EuropeRuRelease" not in ru[:v]
            or b"08Milestone" not in raw[:v]
        ):
            raise ValueError("unexpected build")
        results.append((checksum(ru), ru, compiled[i]))
    if len(results) != 504 or len(miss) != 6:
        raise ValueError("unexpected coverage")
    payload = b"".join(
        struct.pack("<IIQ", len(raw), len(code) // 4, h) + raw + code
        for h, raw, code in sorted(results)
    )
    (out / ("us-compact.nfsp" if us else "ru-compact.nfsp")).write_bytes(
        struct.pack("<8sIIQ", b"NFSSPV", 1, len(results), checksum(payload)) + payload
    )
    if not us:
        Path("build/ru-queries.bin").write_bytes(queries)
    print(json.dumps(dict(records=len(results), unresolved=miss), indent=2))


if __name__ == "__main__":
    generate(sys.argv[1:] == ["us"])
