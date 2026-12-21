import struct, mmap


def jd(b):
    n = struct.unpack_from("<I", b, 8)[0]
    p = 16
    out = bytearray()
    a = c = 1
    while len(out) < n:
        if a == 1:
            a = b[p] | 256
            p += 1
        if c == 1:
            c = b[p] | 256
            p += 1
        if a & 1:
            x, y = b[p : p + 2]
            p += 2
            if c & 1:
                d = (x & 15) + 1
                l = ((x >> 4) << 8) + y + 3
            else:
                d = ((x & 224) << 3) + y + 17
                l = (x & 31) + 3
            c >>= 1
            for _ in range(l):
                out.append(out[-d])
        else:
            out.append(b[p])
            p += 1
        a >>= 1
    return out


def entries(b, i):
    p = b.find(bytes.fromhex("03003133" if i == 0xC24000 else "04401300"), i) + 8
    assert p >= 8
    for j in range(p, p + struct.unpack_from("<I", b, p - 4)[0], 24):
        h, o, n, r = struct.unpack_from("<4I", b, j)
        k = i + o
        blocks = []
        while k < i + o + n:
            assert b[k : k + 4] == bytes.fromhex("22114455")
            z = struct.unpack_from("<I", b, k + 8)[0]
            assert z
            blocks.append(b[k + 24 : k + z])
            k += z
        assert (
            k == i + o + n
            and sum(struct.unpack_from("<I", t, 8)[0] for t in blocks) == r
        )
        yield h, blocks


from PIL import Image


def unt(data, w, h, bc3=False, codec=None):
    # Xbox tiled address to BC block coordinates, then reverse 16-bit words.
    shift = 4 if bc3 else 3
    block = 1 << shift
    assert len(data) == w * h * block // 16
    out = bytearray(len(data))
    # Xenos 2D tiling. The bank comes from Y bit 4, while the pipe
    # selection depends on X bits 3-4 and Y bit 3.
    for i in range(len(data) // block):
        y, x = divmod(i, w // 4)
        tile = (y // 32) * (w // 128) + x // 32
        offset = (tile * 64 + (y // 2 % 8) * 8 + x % 8) * block
        pipe = (x // 8 % 4) ^ ((y // 8 % 2) * 2)
        a = (
            (offset & 15)
            | ((offset & 16) << 1)
            | ((offset & 224) << 3)
            | ((offset >> 8) << 12)
            | ((y & 1) << 4)
            | (pipe << 6)
            | ((y & 16) << 7)
        )
        out[i * block : (i + 1) * block] = data[a : a + block]
    out[::2], out[1::2] = out[1::2], out[::2]
    return Image.frombytes(
        "RGB" if codec==5 else "RGBA", (w, h), bytes(out), "bcn", codec or (3 if bc3 else 1)
    )


import re, hashlib
from pathlib import Path
import numpy as np

root = Path("game/NFSPS/NFS")
dest = Path("private/ctsv")
dest.mkdir(exist_ok=True)


def chunks(b, start, end):
    while start < end:
        t, n = struct.unpack_from("<II", b, start)
        start += 8
        assert start + n <= end
        if t >> 31:
            yield from chunks(b, start, start + n)
        else:
            yield t, start, start + n
        start += n


# First-level textures in the CTSV pack. Coordinates in the preview atlas.
textures = {
    0xC2C0C72A: ("details", 0, 0, 512),
    0x4F46869C: ("tail", 512, 0, 256),
    0xF4CB72AB: ("head", 768, 0, 256),
    0x947BA2A: ("cabin", 1024, 0, 256),
    0x1B8DDA13: ("rim", 512, 256, 256),
}


def extract():
    for num in range(17, 21):
        with (root / f"{num}CARS.BIN").open("rb") as f, mmap.mmap(
            f.fileno(), 0, access=mmap.ACCESS_READ
        ) as b:
            packs = [
                i
                for i in range(0, len(b), 2048)
                if b[i : i + 4] == bytes.fromhex("00401380")
                and b[i + 48 : i + 60] == b"GEOMETRY.BIN"
            ]
            print(num, len(packs))
            if num != 18:
                continue
            for h, x in entries(b, 0):
                if not all(t[:4] == b"JDLZ" for t in x):
                    continue
                data = jd(x[-1])
                name = data[200:280].split(b"\0")[0].decode("ascii", "ignore")
                if not re.fullmatch("CTSV_KIT00_[A-Z_]+_D", name) or any(
                    t in name for t in ["SPOILER", "GLASS", "DRIVER"]
                ):
                    continue
                (dest / name).write_bytes(data + b"".join(map(jd, x[:-1])))
            for h, x in entries(b, 0xC24000):
                if h in textures:
                    name, _, _, w = textures[h]
                    bc3 = name == "rim"
                    blocks = [x[-1], x[0]] if bc3 or w == 512 else [x[-1]]
                    assert all(k[:4] == b"JDLZ" for k in blocks)
                    unt(b"".join(map(jd, blocks)), w, 256, bc3).save(
                        dest / (name + ".png")
                    )


def mesh(f, materials=False):
    b = f.read_bytes()
    vb = []
    for t, p, e in chunks(b, 0, len(b)):
        if t == 0x134012:
            refs = [struct.unpack_from("<I", b, k)[0] for k in range(p, e, 8)]
        if t == 0x134B02:
            mats = list(range((p + 127) & ~127, e, 128))
        if t == 0x134B01:
            vb.append(b[(p + 127) & ~127 : e])
        if t == 0x134B03:
            idx = np.frombuffer(b[(p + 31) & ~31 : e], ">u2")
    assert len(vb) == len(mats)
    for v, p in zip(vb, mats):
        size, _, stride, first, _, tex, _, n = struct.unpack_from(
            "<IHHIIIII", b, p + 36
        )
        stride &= 255
        assert size == len(v) and stride == 24, (f, size, len(v), stride)
        i = idx[first : first + n].reshape(-1, 3)
        a = np.frombuffer(v, ">f2").reshape(-1, 12)
        assert i.max() < len(a)
        vertices = a[:, [0, 1, 2, 10, 11]].astype("f")
        if materials:
            slots = [refs[k] for k in b[p + 88 : p + 93] if k != 255]
            packed = np.frombuffer(v, ">u4").reshape(-1, 6)[:, 2].astype("i8")
            normals = np.stack(
                [
                    (((packed >> shift) + 512) % 1024 - 512) / 511
                    for shift in (0, 10, 20)
                ],
                axis=1,
            )
            assert first + n <= len(idx)
            yield tex, vertices, i, slots, normals
        else:
            yield tex, vertices, i


def build():
    atlas = Image.new("RGBA", (1280, 720))
    for name, x, y, w in textures.values():
        atlas.paste(Image.open(dest / (name + ".png")).convert("RGB"), (x, y))
    colors = [(212, 104, 32), (25, 45, 63), (35, 38, 44), (178, 183, 191), (65, 68, 72)]
    for j, color in enumerate(colors):
        for k in range(256):
            atlas.paste(
                tuple(
                    min(255, int(c * (0.36 + k / 245) + 75 * (k / 255) ** 12))
                    for c in color
                )
                + (255,),
                (k, 300 + j * 16, k + 1, 316 + j * 16),
            )
    vertices = []
    indices = []
    count = 0
    details = 0
    for f in sorted(dest.glob("CTSV_KIT00_*_D")):
        name = f.name[11:-2]
        wheel = name.startswith(("WHEEL", "BRAKE_"))
        for tex, a, ix in mesh(f):
            for side in ([-1, 1] if wheel else [0]):
                v = a.copy()
                if wheel:
                    v[:, 0] += 1.44 if "FRONT" in name else -1.42
                    v[:, 1] = side * (0.89 - v[:, 1])
                xyz = v[:, :3]
                if tex in textures:
                    _, x, y, w = textures[tex]
                    v[:, 3:] = (np.clip(v[:, 3:], 0.002, 0.998) * [w, 256] + [x, y]) / [
                        1280,
                        720,
                    ]
                    details += len(ix)
                else:
                    j = (
                        1
                        if "WINDOW" in name
                        else (
                            2
                            if "WHEEL" in name
                            else (
                                3
                                if "LIGHT" in name or wheel
                                else 0 if tex == 0xAD7540EA else 4
                            )
                        )
                    )
                    t = xyz[ix]
                    norm = np.cross(t[:, 1] - t[:, 0], t[:, 2] - t[:, 0])
                    ns = np.zeros_like(xyz)
                    for col in ix.T:
                        np.add.at(ns, col, norm)
                    ns /= np.maximum(np.linalg.norm(ns, axis=1, keepdims=True), 1e-8)
                    v[:, 3] = (
                        0.5 + 254 * np.abs(np.sum(ns * [0.32, -0.38, 0.86], axis=1))
                    ) / 1280
                    v[:, 4] = (308 + j * 16) / 720
                vertices.append(v)
                indices.append(ix.astype("I") + count)
                count += len(v)
    vs = np.concatenate(vertices)
    ix = np.concatenate(indices)
    assert np.isfinite(vs).all() and ix.max() < count
    print(len(vertices), count, len(ix), details, vs.min(0), vs.max(0))
    save(dest, atlas, vs, ix)


def save(dest, atlas, vs, ix):
    count = len(vs)
    data = Path("build/probe.bin").read_bytes()
    pos = 0
    stages = {}
    for k in range(186):
        size = struct.unpack_from("<I", data, pos + 12)[0]
        pos += 16
        stages[k] = data[pos : pos + size]
        pos += size
    assert (
        hashlib.sha256(stages[3]).hexdigest()
        == "b2172b49ce5e3ab1e1df6619f8bc2c1ad2fe9735304f926048794d02c7fc5029"
    )
    assert (
        hashlib.sha256(stages[185]).hexdigest()
        == "0166970035b0df5c5b0106136f33ffabe0e2a316c704a2d2e3c5979d2e70fe69"
    )
    (dest / "car.bin").write_bytes(
        stages[185]
        + atlas.tobytes()
        + stages[3]
        + struct.pack("<II", count, ix.size)
        + vs.tobytes()
        + ix.tobytes()
    )


if __name__ == "__main__":
    extract()
    build()
