"""Decode the 30 FB variant in Xbox 360 ProStreet HUFF chunks."""

import struct


def decode(block):
    if len(block) < 23 or block[:4] != b"HUFF" or block[16:18] != bytes.fromhex("30fb"):
        raise ValueError("unsupported HUFF header")
    size, packed = struct.unpack_from("<II", block, 8)
    if (
        size != int.from_bytes(block[18:21], "big")
        or not 0 < size <= 32768
        or not 6 < packed <= len(block) - 16
    ):
        raise ValueError("HUFF length mismatch")
    escape = block[21]
    bits = "".join(format(v, "08b") for v in block[22 : 16 + packed])
    pos = 0

    def read(n):
        nonlocal pos
        pos += n
        if pos > len(bits):
            raise ValueError("short HUFF stream")
        return int(bits[pos - n : pos], 2)

    def number():
        nonlocal pos
        end = bits.find("1", pos, pos + 16)
        if end < 0:
            raise ValueError("bad HUFF integer")
        n = end - pos + 2
        pos = end + 1
        return (1 << n) + read(n) - 4

    # Canonical code lengths, followed by ranks in a circular unused alphabet.
    codes = []
    base = 0
    for width in range(1, 17):
        base *= 2
        count = number()
        if base + count > 1 << width or len(codes) + count > 256:
            raise ValueError("invalid tree")
        codes.extend(format(k, f"0{width}b") for k in range(base, base + count))
        base += count
        if base == 1 << width:
            break
    else:
        raise ValueError("incomplete tree")
    alphabet = list(range(256))
    cursor = 0
    table = {}
    for code in codes:
        cursor = (cursor + number()) % len(alphabet)
        table[code] = alphabet.pop(cursor)
    out = bytearray()
    while len(out) < size:
        for n in range(1, width + 1):
            ch = table.get(bits[pos : pos + n])
            if ch is not None:
                pos += n
                break
        else:
            raise ValueError(
                (len(out), size, pos, len(bits), len(table), width, block[:24].hex())
            )
        if ch != escape:
            out.append(ch)
            continue
        run = number()
        if run:
            if not out or len(out) + run > size:
                raise ValueError("invalid HUFF run")
            out.extend(bytes([out[-1]]) * run)
        elif read(1):
            raise ValueError("early HUFF end")
        else:
            out.append(read(8))
    return out
