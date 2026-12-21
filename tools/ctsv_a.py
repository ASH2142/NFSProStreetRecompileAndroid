"""Private 711A72AA CTS-V LOD A preview. Keep extracted assets out of the APK."""

import json, re, struct
from collections import Counter
import numpy as np
from PIL import Image
from ctsv import root, dest, entries, jd, unt, chunks, mesh, save
from huff import decode
from inspect_car_fx import inspect

folder = dest / "lod-a"
folder.mkdir(exist_ok=True)
stats = Counter()


def unpack(blocks):
    result = bytearray()
    for b in blocks[-1:] + blocks[:-1]:
        tag = b[:4].decode()
        data = {"JDLZ": jd, "HUFF": decode}[tag](b)
        assert len(data) == struct.unpack_from("<I", b, 8)[0]
        stats[tag] += 1
        result += data
    return result


def texture(header, fmt, data):
    key = struct.unpack_from("<I", header, 12)[0]
    w, h = struct.unpack_from("<HH", header, 40)
    name = header[89 : 89 + header[88]].split(b"\0")[0].decode("ascii")
    assert re.fullmatch(r"[A-Za-z0-9_]+", name)
    # Xenos format numbers 18/19/20 are BC1/2/3. Small levels occupy a full tile.
    code = fmt & 63
    record = dict(name=name, width=w, height=h, format=code)
    if code in (18, 19, 20, 49) and min(w, h) >= 128:
        length = w * h // (2 if code == 18 else 1)
        im = unt(data[:length], w, h, code != 18, 5 if code == 49 else code - 17)
        im.save(folder / (name + ".png"))
    return key, record


def extract():
    b = (root / "18CARS.BIN").read_bytes()
    parts = []
    for key, blocks in entries(b, 0):
        a = unpack(blocks)
        assert (
            struct.unpack_from("<I", a, 32)[0] == key
            and len(a) == 8 + struct.unpack_from("<I", a, 4)[0]
        )
        name = a[200:280].split(b"\0")[0].decode("ascii", "ignore")
        if re.fullmatch("CTSV_KIT00_[A-Z_]+_A", name):
            f = folder / name
            f.write_bytes(a)
            parts.append(f)
    textures = {}
    for key, blocks in entries(b, 0xC24000):
        a = unpack(blocks)
        h, record = texture(a[-156:], a[-12], a)
        assert h == key
        textures[h] = record
    b = (root / "00GLOBAL.BIN").read_bytes()
    wanted = {
        slot for f in parts for _, _, _, slots, _ in mesh(f, True) for slot in slots
    }
    for off in (0x2FF2800, 0x352F800):
        table = {
            t: (p, e)
            for t, p, e in chunks(
                b, off, off + 8 + struct.unpack_from("<I", b, off + 4)[0]
            )
        }
        p, end = table[0x33310004]
        fmt, last = table[0x33310005]
        base = (table[0x33320003][0] + 2047) & ~2047
        for k in range(fmt, last, 32):
            row = b[p : p + 89 + b[p + 88]]
            p += len(row)
            h = struct.unpack_from("<I", row, 12)[0]
            if h in wanted or h == 0x7E16A782:
                pos = base + struct.unpack_from("<I", row, 20)[0]
                _, textures[h] = texture(row, b[k + 20], memoryview(b)[pos:])
        assert p == end
    print(stats, len(parts), len(textures))
    return sorted(parts), textures


def build(parts, textures):
    atlas = Image.new("RGBA", (1280, 720))
    # Large tiles for primary surfaces, smaller ones for details.
    tiles = {}
    keys = [
        0xC2C0C72A,
        0x4F46869C,
        0xF4CB72AB,
        0x947BA2A,
        0x1B8DDA13,
        0xE5F6A5ED,
        0xD580906A,
        0x63B9FE74,
        0xE4CEA024,
        0xBEBC83C2,
        0x48A68363,
        0x3C83E075,
        0x9CE8CB24,
    ]
    for j, key in enumerate(keys):
        name = textures[key]["name"]
        im = Image.open(folder / (name + ".png"))
        if j == 0:
            x, y, w, h = 0, 0, 512, 256
        elif j < 9:
            x, y, w, h = ((j + 1) % 5) * 256, ((j + 1) // 5) * 256, 256, 256
        else:
            x, y, w, h = (j - 9) * 128, 512, 128, 128
        im = im.resize((w, h))
        if key not in (0xD580906A, 0x48A68363, 0x3C83E075, 0x9CE8CB24):
            im = im.convert("RGB")
        atlas.paste(im, (x, y))
        tiles[key] = (x, y, w, h)
    for j, (color, alpha) in enumerate(
        [
            ((166, 179, 196), 255),
            ((40, 72, 97), 165),
            ((64, 70, 78), 255),
            ((25, 28, 33), 255),
        ]
    ):
        for k in range(256):
            atlas.paste(
                tuple(
                    min(255, int(c * (0.23 + 0.82 * k / 255) + 100 * (k / 255) ** 14))
                    for c in color
                )
                + (alpha,),
                (k, 648 + j * 16, k + 1, 664 + j * 16),
            )
    preset = inspect((root / "00GLOBAL.BIN").read_bytes(), folder)
    normal_keys = [0x3E37E1BA, 0x37E65F77, 0x3A337801, 0x52F745B1]
    for j, key in enumerate(normal_keys + [0x7E16A782]):
        im = Image.open(folder / (textures[key]["name"] + ".png")).convert("RGB")
        atlas.paste(im.resize((128 if j < 4 else 256, 128)), (512 + j * 128, 512))
    atlas.save(folder / "atlas.png")
    paint = []
    vs = []
    groups = [[], [], []]
    count = 0
    report = []
    mapped = 0
    for f in parts:
        name = f.name[11:-2]
        if "SPOILER" in name or name == "DRIVER":
            continue
        wheel = name.startswith(("WHEEL", "BRAKE_", "BRAKEROTOR"))
        for mat, a, ix, slots, normals in mesh(f, True):
            key = slots[0] if slots else None
            group = (
                2
                if "WINDOW" in name or "GLASS" in name
                else 1 if key in (0xD580906A, 0x48A68363, 0xCC7AEEF9, 0xCC772AFB) else 0
            )
            report.append(
                dict(
                    part=name,
                    material=hex(mat),
                    slots=[hex(k) for k in slots],
                    triangles=len(ix),
                    diffuse=key in tiles,
                )
            )
            for side in ([-1, 1] if wheel else [0]):
                v = a.copy()
                if wheel:
                    v[:, 0] += 1.44 if "FRONT" in name else -1.42
                    v[:, 1] = side * (0.89 - v[:, 1])
                if "SEAT" in name:
                    v[:, 1] += 0.38 if "LEFT" in name else -0.38
                if key in tiles:
                    x, y, w, h = tiles[key]
                    v[:, 3:] = (
                        np.clip(v[:, 3:], 0, 1) * [w - 1, h - 1] + [x + 0.5, y + 0.5]
                    ) / [1280, 720]
                    mapped += len(ix)
                else:
                    j = (
                        0
                        if mat == 0xAD7540EA
                        else (
                            1
                            if "WINDOW" in name
                            else 3 if key in (0xCC7AEEF9, 0xCC772AFB, 0x27FF2DC) else 2
                        )
                    )
                    shade = np.clip(
                        0.24 + 0.72 * normals[:, 2] + 0.16 * normals[:, 0], 0, 1
                    )
                    v[:, 3] = (0.5 + 255 * shade) / 1280
                    v[:, 4] = (656 + 16 * j) / 720
                # Vertex inputs for GPU lighting. A factory-intact panel does
                # not use the DAMAGE_N map.
                kind = 1 if mat == 0xAD7540EA else 2 if "WINDOW" in name else 0
                normal = (
                    normal_keys.index(slots[1]) + 1
                    if len(slots) > 1 and slots[1] in normal_keys
                    else 0
                )
                ns = normals.copy()
                if wheel:
                    ns[:, 1] *= -side
                paint.append(np.column_stack((ns, np.full(len(v), kind + 4 * normal))))
                if key not in tiles:
                    v[:, 3] = 128 / 1280
                vs.append(v)
                groups[group].append(ix.astype("I") + count)
                count += len(v)
    v = np.concatenate(vs)
    ix = np.concatenate(sum(groups, []))
    assert np.isfinite(v).all() and ix.max() < count
    save(folder, atlas, v, ix)
    with (folder / "car.bin").open("ab") as out:
        out.write(b"GPU2" + np.concatenate(paint).astype("<f4").tobytes())
        out.write(
            struct.pack(
                "<50f",
                *(
                    preset["diffuse"]
                    + preset["specular1"]
                    + preset["specular2"]
                    + preset["env"]
                    + preset["other"]
                )
            )
        )
    (folder / "materials.json").write_text(
        json.dumps(
            dict(textures={hex(k): r for k, r in textures.items()}, sections=report),
            indent=2,
        )
    )
    print(
        "parts",
        len(set(r["part"] for r in report)),
        "vertices",
        count,
        "triangles",
        len(ix),
        "mapped",
        mapped,
    )


if __name__ == "__main__":
    build(*extract())
