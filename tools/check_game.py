"""Read-only Xbox 360 package inventory. No executable loading or patching."""
import argparse
import hashlib
import json
from pathlib import Path
import struct
import sys

# Wivi2013/prostreet-nx 9d6a213, sc/scripts/{build_switch,stage_title_update}.py
US_XEX = "4f8b623a2a1ed06555b57da4e70411574ac962bce4b81bb100629ecc518275c2"
US_TU = "da5848b5a5044dbaa33842c67c48ebf8d6cc69791259f319a33682ebc8886c0e"
TITLE = 0x45410822


def field(buf, key):
    if buf[:4] != b'XEX2':
        raise ValueError('Expected XEX2')
    count, = struct.unpack_from('>I', buf, 20)
    if count > (len(buf)-24)//8:
        raise ValueError('Truncated optional headers')
    for index in range(count):
        tag, offset = struct.unpack_from('>II', buf, 24 + 8*index)
        if tag == key:
            return offset
    raise ValueError(f'Missing XEX2 field {key:#x}')


def patch_header(data):
    # Only the first block of default.xexp is needed for this layout.
    header, = struct.unpack_from('>I', data, 0x340)
    base = (header + 4095) & ~4095
    if data[0x3a9] or not data[0x37b] & 1 or data[0x37c:0x381] != b'\x01\0\0\0\0':
        raise ValueError('Unsupported STFS table layout')
    table = data[base+4096:base+8192]
    for off in range(0, len(table), 64):
        entry = table[off:off+64]
        if entry[:entry[40] & 63] != b'default.xexp':
            continue
        block = int.from_bytes(entry[47:50], 'little')
        if block >= 170:
            raise ValueError('Patch header outside first STFS group')
        start = base + (block+1)*4096
        buf = data[start:start+4096]
        size, target, source, digest = struct.unpack_from('>III20s', buf, field(buf, 0x5ff))
        if size < 32:
            raise ValueError('Invalid patch descriptor')
        return source, target, digest
    raise ValueError('Missing default.xexp')


def inspect(root):
    folder = root/'NFSPS'
    xex = (folder/'default.xex').read_bytes()
    media, version, _, title = struct.unpack_from('>4I', xex, field(xex, 0x40006))
    security, = struct.unpack_from('>I', xex, 16)
    if security + 264 > len(xex):
        raise ValueError('Truncated XEX2 security info')
    # Match the patch source as in ReXGlue XexModule::ApplyPatch.
    # This compares identifiers only, not the authenticity of the signature.
    signature_id = hashlib.sha1(xex[security+8:security+264]).digest()
    digest = hashlib.sha256(xex).hexdigest()
    result = dict(title=f'{title:08X}', media=f'{media:08X}', base=f'{version:08X}',
                  xex_sha256=digest, nx_xex=digest == US_XEX, updates=[])
    for path in sorted(root.glob('*/Cache/TU_*')):
        data = path.read_bytes()
        if data[:4] not in (b'LIVE', b'PIRS', b'CON '):
            raise ValueError('Unknown package format')
        kind, = struct.unpack_from('>I', data, 0x344)
        mid, _, _, tid = struct.unpack_from('>4I', data, 0x354)
        source, target, digest_source = patch_header(data)
        sha = hashlib.sha256(data).hexdigest()
        result['updates'].append(dict(file=path.name, media=f'{mid:08X}', title=f'{tid:08X}',
            source=f'{source:08X}', target=f'{target:08X}', sha256=sha, nx_update=sha == US_TU,
            source_digest_match=(digest_source == signature_id),
            metadata_match=(kind == 0xb0000 and tid == title == TITLE and mid == media and version == source)))
    result['dlc_headers'] = 0
    for path in (root/'45410822'/'00000002').glob('*'):
        if not path.is_file() or path.name.startswith('.'):
            continue
        with path.open('rb') as stream:
            h = stream.read(0x364)
        if h[:4] in (b'LIVE',b'PIRS',b'CON ') and struct.unpack_from('>I24xI', h, 0x344) == (2,TITLE):
            result['dlc_headers'] += 1
    result['movies'] = len(list((folder/'Movies').glob('*.vp6')))
    result['archives'] = len(list((folder/'NFS').glob('*.BIN')))
    result['shader_packages'] = len(list(root.rglob('*.nfsp')))
    result['nx_pair'] = result['nx_xex'] and any(t['nx_update'] for t in result['updates'])
    return result


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', nargs='?', type=Path, default=Path('game'))
    parser.add_argument('--require-nx', action='store_true')
    args = parser.parse_args()
    try:
        report = inspect(args.root)
    except (ValueError, OSError, IndexError, struct.error) as error:
        sys.exit(f'Cannot inspect input: {error}')
    print(json.dumps(report, indent=2))
    if args.require_nx and not report['nx_pair']:
        sys.exit(2)
