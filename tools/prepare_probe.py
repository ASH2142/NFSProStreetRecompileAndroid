"""Prepare temporary layout-compatibility inputs for the private Horizon test."""
import hashlib
from pathlib import Path
import struct
import subprocess
import sys

source = Path(sys.argv[1]).read_bytes()
assert hashlib.sha256(source).hexdigest() == '8bdf6372517c2a62fd149342c1fc9f5b10d34d0ae6b2d8ff4d484aa5d6bbc8f6'
offset = 24
records = []
for number in range(505):
    size, words = struct.unpack_from('<II', source, offset)
    offset += 16 + size
    code = list(struct.unpack_from(f'<{words}I', source, offset))
    offset += words * 4
    j = 5
    locations, types, inputs, outputs, bindings, sets = {}, {}, {}, {}, {}, {}
    while j < words:
        length, op = divmod(code[j], 65536)
        assert 0 < length <= words-j
        t = code[j+1:j+length]
        if op == 71:
            if t[1] == 30:
                locations[t[0]] = t[2]
            if t[1] == 33:
                bindings[t[0]] = j+3
            if t[1] == 34:
                sets[t[0]] = j+3
        if op == 15:
            stage = t[0]
        if op in (21,22):
            types[t[0]] = 'f' if op == 22 else ('i' if t[2] else 'u')
        if op == 23:
            types[t[0]] = types.get(t[1], '?') + str(t[2])
        if op == 32:
            types[t[0]] = types.get(t[2], '?')
        if op == 59 and t[2] in (1,3) and t[1] in locations:
            (inputs if t[2] == 1 else outputs)[locations[t[1]]] = types[t[0]]
        j += length
    # Match the four-set layout used by the mobile renderer.
    occupied = set()
    for resource, index in sets.items():
        slot = bindings[resource]
        if code[index] == 2:
            code[slot] += 1
        if code[index] >= 2:
            code[index] -= 1
        pair = (code[index], code[slot])
        assert pair not in occupied and pair in {(0,0),(1,0),(1,1),(2,0),(3,0),(3,1),(3,2)}
        occupied.add(pair)
    binary = struct.pack(f'<{words}I', *code)
    subprocess.run([sys.argv[2], '--target-env', 'vulkan1.2', '-'], input=binary, check=True)
    records.append((stage, inputs, outputs, binary))

# One vertex stage supplying every fragment input. No game draw is issued.
required = {k:v for stage,ins,_,_ in records if stage == 4 for k,v in ins.items()}
anchor = next(i for i,(stage,_,outs,_) in enumerate(records)
              if stage == 0 and required.items() <= outs.items())
ordered = [records[anchor]] + records[:anchor] + records[anchor+1:]
with Path(sys.argv[3]).open('wb') as out:
    for stage, inputs, outputs, binary in ordered:
        assert all(v in ('u4','f4') and k < 32 for k,v in inputs.items())
        used = sum(1 << k for k in inputs)
        uints = sum(1 << k for k,v in inputs.items() if v == 'u4')
        out.write(struct.pack('<IIII',stage,used,uints,len(binary)))
        out.write(binary)
print('Validated', len(ordered), 'compact modules. Reference VS index', anchor)

# Optional CTS-V pipeline test. Indices in fx.json refer to original NFSSPV
# order, not the reordered list used by the single-stage probe.
if len(sys.argv)==5:
    import json
    groups=json.loads(Path(sys.argv[4]).read_text())['pairs']
    assert len(groups)==6
    with Path(sys.argv[3]).with_name('pairs.bin').open('wb') as out:
        for group in groups.values():
            vs,fs=(group[s]['record'][0] for s in ('vs','ps'))
            vertex,fragment=records[vs],records[fs]
            assert vertex[0]==0 and fragment[0]==4
            assert fragment[1].items()<=vertex[2].items()
            used=sum(1<<k for k in vertex[1])
            uints=sum(1<<k for k,t in vertex[1].items() if t=='u4')
            out.write(struct.pack('<6I',vs,fs,used,uints,len(vertex[3]),len(fragment[3])))
            out.write(vertex[3]+fragment[3])
Path(sys.argv[3]).with_suffix('.order').write_text(f"{anchor} {hashlib.sha256(Path(sys.argv[3]).read_bytes()).hexdigest()}\n")
