"""Match RU physical shader payloads, then join embedded PDB hints by pass."""

import re, struct, json
from collections import defaultdict, Counter
from pathlib import Path


def key(name):
    value = -1
    for ch in name.encode("ascii"):
        value = (value * 33 + ch) & 0xFFFFFFFF
    return value


def inspect(b, out):
    d = Path("private/711A72AA/shaders/nfsps_shaders.nfsp").read_bytes()
    pos = 24
    sh = defaultdict(list)
    for i in range(struct.unpack_from("<I", d, 12)[0]):
        n, w, h = struct.unpack_from("<IIQ", d, pos)
        pos += 16
        virtual = struct.unpack_from(">I", d, pos + 4)[0]
        sh[d[pos + virtual : pos + n]].append(i)
        pos += n + 4 * w
    assert pos == len(d)
    found = {}
    counts = Counter()
    for m in re.finditer(rb"\x10\x2a\x11[\x00\x01]", b):
        p = m.start()
        v, x = struct.unpack_from(">II", b, p + 4)
        if not (36 <= v and x >= 12 and v + x <= 65536):
            continue
        name = (
            b[p + 44 : p + v]
            .split(b"\0")[0]
            .split(b"\\")[-1]
            .decode("ascii", "replace")
        )
        payload = b[p + v : p + v + x]
        ids = sh.get(payload, [])
        counts["unique" if len(ids) == 1 else "unmatched"] += 1
        found[payload[-12:]] = dict(effect=name, record=ids, offset=hex(p))
    pairs = defaultdict(dict)
    for m in re.finditer(
        rb'<shader entrypoint="(\w*HighLOD)" target="([vp]s)_3_0"[^>]*?FxlTechnique="(\d+)"[^>]*?FxlPass="(\d+)"[^>]*?pdbHint="([0-9a-f-]+)"',
        b,
    ):
        entry, stage, tech, ps, hint = [x.decode() for x in m.groups()]
        item = found.get(bytes.fromhex(hint.replace("-", "")))
        if not item or item["effect"] not in [
            "car.fx.updb",
            "carvinyl.fx.updb",
            "carnormalmap.fx.updb",
        ]:
            continue
        pairs[item["effect"] + ":" + tech + ":" + ps][stage] = dict(
            **item, entry=entry, hint=hint
        )
    assert len(pairs) == 6 and all(set(pair) == {"vs", "ps"} for pair in pairs.values())
    assert b[0x3D69FA0:0x3D69FA5] == b"CTSV\0"
    assert struct.unpack_from("<I", b, 0x3D6A06C)[0] == key("GLOSS_L1_COLOR17")
    assert struct.unpack_from("<I", b, 0x3D97038)[0] == key("SWATCH_COLOR17")
    assert struct.unpack_from("<I", b, 0x3D97030)[0] == key("METPAINTSILVER")
    presets = {}
    for match in re.finditer(rb"\x00\x52\x13\x00\x1c\x01\x00\x00", b):
        p = match.start()
        name = b[p + 28 : p + 92].split(b"\0")[0].decode("ascii", "replace")
        if name not in ("METPAINTSILVER", "REGPAINTSILVER"):
            continue
        assert struct.unpack_from("<I", b, p + 20)[0] == key(name)
        f = struct.unpack_from("<50f", b, p + 92)
        presets[name] = dict(
            offset=hex(p),
            diffuse=f[:14],
            specular1=f[14:25],
            specular2=f[25:36],
            env=f[36:47],
            other=f[47:],
        )
    report = dict(
        physical=dict(counts),
        pairs=dict(pairs),
        defaultBasePaint="GLOSS_L1_COLOR17",
        swatch17="METPAINTSILVER",
        linkConfirmed=False,
        presets=presets,
    )
    (out / "fx.json").write_text(json.dumps(report, indent=2))
    print(counts, {k: [v[s]["record"] for s in ("vs", "ps")] for k, v in pairs.items()})
    return presets["METPAINTSILVER"]


if __name__ == "__main__":
    inspect(
        Path("game/NFSPS/NFS/00GLOBAL.BIN").read_bytes(), Path("private/ctsv/lod-a")
    )
