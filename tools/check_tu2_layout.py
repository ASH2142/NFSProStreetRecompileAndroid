"""Compare XexTool section metadata against ProStreet NX 9d6a213. No code execution."""
import hashlib
import json
from pathlib import Path
import re
import struct
import sys
try:
    import tomllib
except ImportError:
    import tomli as tomllib
from check_game import field


def analyze(folder, config):
    idc = (folder/'tools/sections.idc').read_text()
    raw = (folder/'game_root/default.xex').read_bytes()
    media, version, _, title = struct.unpack_from('>4I', raw, field(raw, 0x40006))
    security, = struct.unpack_from('>I', raw, 16)
    image_size, = struct.unpack_from('>I', raw, security+4)
    cfg = tomllib.loads(config.read_text())
    sections = re.findall(r'SetupSection\((0x\w+), (0x\w+), "CODE", \d+, "\.text"', idc)
    if len(sections) != 1:
        raise ValueError('Expected one .text section')
    start, end = [int(x, 16) for x in sections[0]]
    imports = {int(x, 16) for x in re.findall(r'SetupImportFunc\(0x\w+, (0x\w+)', idc)}
    funcs = {int(k,16):v for k,v in cfg['functions'].items()}
    tables = cfg['switch_tables']
    groups = dict(functions=list(funcs), switches=[x['address'] for x in tables],
                  targets=[a for x in tables for a in x['labels']],
                  hooks=[x['address'] for x in cfg['midasm_hook']], crt=list(cfg['rexcrt'].values()),
                  parents=[v['parent'] for v in funcs.values() if 'parent' in v])
    check = {}
    for name, addresses in groups.items():
        check[name] = dict(count=len(addresses), unique=len(set(addresses)),
            invalid=[hex(a) for a in addresses if a%4 or not start <= a < end],
            import_collisions=sorted(map(hex,set(addresses)&imports)))
    bounds = {a:v.get('end',a+v.get('size',0)) for a,v in funcs.items() if 'end' in v or 'size' in v}
    return dict(sha256=hashlib.sha256(raw).hexdigest(), title=f'{title:08X}', media=f'{media:08X}',
                version=hex(version), image_size=hex(image_size), code_start=hex(start),
                code_end_exclusive=hex(end), code_size=hex(end-start), nx_code_size='0x9c63d4',
                delta_bytes=end-start-0x9c63d4, nx_version_match=version==0x20b,
                nx_layout_match=(start,end-start,image_size)==(0x82140000,0x9c63d4,0x1190000),
                import_count=len(imports), address_checks=check, function_ranges=len(bounds),
                invalid_ranges=[hex(a) for a,b in bounds.items() if not start<=a<b<=end or b%4],
                instruction_equivalence='unknown')


if __name__ == '__main__':
    print(json.dumps(analyze(Path(sys.argv[1]), Path(sys.argv[2])), indent=2))
