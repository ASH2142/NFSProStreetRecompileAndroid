"""Extract a single private test image and its matching compact shader."""
import hashlib
from pathlib import Path
import struct
import subprocess
import sys

ffmpeg, probe, movie = sys.argv[1:]
data = Path(probe).read_bytes()
pos = 0
for index in range(186):
    stage, mask, uints, size = struct.unpack_from('<4I', data, pos)
    pos += 16
    shader = data[pos:pos+size]
    pos += size
if hashlib.sha256(shader).hexdigest() != '0166970035b0df5c5b0106136f33ffabe0e2a316c704a2d2e3c5979d2e70fe69':
    raise ValueError('Expected compact NFSSPV fragment 185')
pixels = subprocess.check_output([ffmpeg,'-v','error','-i',movie,'-ss','5','-frames:v','1',
                                  '-pix_fmt','rgba','-f','rawvideo','-'])
if len(pixels) != 1280*720*4:
    raise ValueError('Expected one 720p frame')
Path('build/frame.bin').write_bytes(shader + pixels)
