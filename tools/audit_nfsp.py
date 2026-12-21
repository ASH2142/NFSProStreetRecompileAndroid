"""Read-only NFSSPV v1 container audit. Requires xxhash and NDK spirv-val."""
from collections import Counter
import hashlib
import json
from pathlib import Path
import struct
import subprocess
import sys
import xxhash


def check(ok, why):
    if not ok:
        raise ValueError(why)


def audit(path, validator):
    data = path.read_bytes()
    magic, version, count, checksum = struct.unpack_from('<8sIIQ', data)
    check(magic == b'NFSSPV\0\0' and version == 1 and 0 < count <= 4096, 'header')
    check(xxhash.xxh3_64_intdigest(data[24:]) == checksum, 'payload checksum')
    pos = 24
    previous = None
    stages, versions, sets, capabilities, results = (Counter() for _ in range(5))
    for index in range(count):
        size, words, expected = struct.unpack_from('<IIQ', data, pos)
        pos += 16
        check(24 <= size <= 65536 and 5 <= words <= 1048576, 'record length')
        original = data[pos:pos+size]
        pos += size
        signature, virtual, physical = struct.unpack_from('>III', original)
        check(signature & ~0x21 == 0x102a1100 and virtual >= 36 and physical > 0
              and physical % 4 == 0 and virtual + physical == size, 'container')
        check(xxhash.xxh3_64_intdigest(original) == expected, 'record checksum')
        key = (expected, original)
        check(previous is None or previous < key, 'sort order')
        previous = key
        code = data[pos:pos+words*4]
        pos += words*4
        w = struct.unpack(f'<{words}I', code)
        check(w[0] == 0x07230203 and w[4] == 0, 'SPIR-V header')
        versions[hex(w[1])] += 1
        used, caps = set(), set()
        offset = 5
        entry = []
        while offset < words:
            length, op = divmod(w[offset], 65536)
            check(length and offset+length <= words, 'instruction bounds')
            if op == 15:
                entry.append(w[offset+1])
            elif op == 17:
                caps.add(w[offset+1])
            elif op == 71 and length >= 4 and w[offset+2] == 34:
                used.add(w[offset+3])
            offset += length
        check(entry == ([0] if signature & 1 else [4]), 'stage')
        stages['vertex' if entry[0] == 0 else 'fragment'] += 1
        sets.update(used)
        capabilities.update(caps)
        for env in ('vulkan1.1','vulkan1.2'):
            proc = subprocess.run([validator,'--target-env',env,'-'],input=code,capture_output=True)
            if proc.returncode:
                check(proc.returncode == 1 and b'error:' in proc.stderr, 'validator failed')
                results[env+' '+proc.stderr.decode().splitlines()[0][:130]] += 1
            else:
                results[env+' OK'] += 1
    check(pos == len(data), 'trailing data')
    return dict(sha256=hashlib.sha256(data).hexdigest(), records=count, stages=stages,
                versions=versions, modules_using_set=sets, modules_by_capability=capabilities, validation=results)


if __name__ == '__main__':
    print(json.dumps(audit(Path(sys.argv[1]), sys.argv[2]), indent=2))
