import json, struct, io, sys
from PIL import Image
src, dst = sys.argv[1], sys.argv[2]
MAX = 1024
b = open(src, 'rb').read()
magic, ver, total = struct.unpack('<4sII', b[:12])
off = 12; chunks = []
while off < len(b):
    ln, typ = struct.unpack('<I4s', b[off:off+8]); chunks.append((typ, b[off+8:off+8+ln])); off += 8 + ln
js = json.loads(chunks[0][1]); binb = chunks[1][1]
bvs = js['bufferViews']
img_bv = {im['bufferView']: i for i, im in enumerate(js.get('images', [])) if 'bufferView' in im}
newbin = bytearray()
for i, bv in enumerate(bvs):
    data = binb[bv.get('byteOffset', 0): bv.get('byteOffset', 0) + bv['byteLength']]
    if i in img_bv:
        im = Image.open(io.BytesIO(data)); im.load()
        hasalpha = im.mode in ('RGBA', 'LA') and im.getchannel('A').getextrema()[0] < 250
        if max(im.size) > MAX:
            r = MAX / max(im.size); im = im.resize((round(im.size[0]*r), round(im.size[1]*r)), Image.LANCZOS)
        out = io.BytesIO()
        if hasalpha:
            im.save(out, 'PNG', optimize=True); mime = 'image/png'
        else:
            im.convert('RGB').save(out, 'JPEG', quality=84, optimize=True); mime = 'image/jpeg'
        js['images'][img_bv[i]]['mimeType'] = mime
        print('image', img_bv[i], len(data), '->', out.tell(), mime, im.size)
        data = out.getvalue()
    while len(newbin) % 4: newbin.append(0)
    bv['byteOffset'] = len(newbin); bv['byteLength'] = len(data)
    newbin += data
while len(newbin) % 4: newbin.append(0)
js['buffers'][0]['byteLength'] = len(newbin)
jb = json.dumps(js, separators=(',', ':')).encode()
while len(jb) % 4: jb += b' '
out = struct.pack('<4sII', b'glTF', 2, 12 + 8 + len(jb) + 8 + len(newbin))
out += struct.pack('<I4s', len(jb), b'JSON') + jb + struct.pack('<I4s', len(newbin), b'BIN\x00') + bytes(newbin)
open(dst, 'wb').write(out); print('total', len(b), '->', len(out))
