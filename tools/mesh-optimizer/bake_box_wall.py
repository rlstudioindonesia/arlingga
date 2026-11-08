"""Tembok bata "dipanggang": tampilan model tembok asli (render ortografis
depan/belakang/atas/kiri/kanan dari tools/... bake.html) ditempel sebagai
tekstur pada balok sederhana (24 vertex, 12 segitiga).

Kenapa: bata pada model asli adalah geometri; saat disederhanakan (decimate)
bata ikut pecah. Balok bertekstur tetap rapi dan sangat ringan.

Pemakaian: bake_box_wall.py DIR_RENDER OUT.glb W H D
  DIR_RENDER berisi front.png back.png top.png left.png right.png
  W H D = ukuran balok (meter, sama dengan model lama agar skala pemanggil tetap).
"""
import io, json, struct, sys
import numpy as np
from PIL import Image

def red_bbox(im):
    a = np.asarray(im.convert('RGB')).astype(int)
    m = (a[..., 0] > 110) & (a[..., 0] > a[..., 1] + 35) & (a[..., 0] > a[..., 2] + 35)
    ys, xs = np.where(m)
    return xs.min(), ys.min(), xs.max() + 1, ys.max() + 1

def main():
    d, out = sys.argv[1], sys.argv[2]
    W, H, D = map(float, sys.argv[3:6])
    im = {k: Image.open(f'{d}/{k}.png').convert('RGB') for k in ('front', 'back', 'top', 'left', 'right')}
    fx0, fy0, fx1, fy1 = red_bbox(im['front'])
    bx0, by0, bx1, by1 = red_bbox(im['back'])
    tx0, ty0, tx1, ty1 = red_bbox(im['top'])
    crops = {
        'front': im['front'].crop((fx0, fy0, fx1, fy1)),
        'back': im['back'].crop((bx0, by0, bx1, by1)),
        'top': im['top'].crop((fx0, ty0, fx1, ty1)),
    }
    for k in ('left', 'right'):
        x0, _, x1, _ = red_bbox(im[k])
        sy0 = int(fy0 / im['front'].height * im[k].height); sy1 = int(fy1 / im['front'].height * im[k].height)
        crops[k] = im[k].crop((x0, sy0, x1, max(sy1, sy0 + 2)))
    # atlas 2048 x 1024: depan | belakang (baris 1), atas | kiri | kanan (baris 2)
    AW, AH = 2048, 1024
    atlas = Image.new('RGB', (AW, AH), (150, 146, 136))
    reg = {'front': (0, 0, 1024, 860), 'back': (1024, 0, 2048, 860),
           'top': (0, 864, 1024, 1024), 'left': (1024, 864, 1400, 1024), 'right': (1400, 864, 1776, 1024)}
    for k, (x0, y0, x1, y1) in reg.items():
        atlas.paste(crops[k].resize((x1 - x0, y1 - y0), Image.LANCZOS), (x0, y0))
    buf = io.BytesIO(); atlas.save(buf, 'JPEG', quality=86, optimize=True); jpg = buf.getvalue()

    hx, hz = W / 2, D / 2
    def uv(k, u, v):  # u,v 0..1 di dalam wilayah (v=0 atas)
        x0, y0, x1, y1 = reg[k]
        return ((x0 + u * (x1 - x0)) / AW, (y0 + v * (y1 - y0)) / AH)
    P, N, T, I = [], [], [], []
    def quad(k, corners, n):  # corners: kiri-atas, kanan-atas, kanan-bawah, kiri-bawah (dilihat dari luar)
        b = len(P)
        for c, (u, v) in zip(corners, ((0, 0), (1, 0), (1, 1), (0, 1))):
            P.append(c); N.append(n); T.append(uv(k, u, v))
        I.extend([b, b + 3, b + 2, b, b + 2, b + 1])
    quad('front', [(-hx, H, hz), (hx, H, hz), (hx, 0, hz), (-hx, 0, hz)], (0, 0, 1))
    quad('back', [(hx, H, -hz), (-hx, H, -hz), (-hx, 0, -hz), (hx, 0, -hz)], (0, 0, -1))
    quad('top', [(-hx, H, -hz), (hx, H, -hz), (hx, H, hz), (-hx, H, hz)], (0, 1, 0))
    quad('left', [(-hx, H, -hz), (-hx, H, hz), (-hx, 0, hz), (-hx, 0, -hz)], (-1, 0, 0))
    quad('right', [(hx, H, hz), (hx, H, -hz), (hx, 0, -hz), (hx, 0, hz)], (1, 0, 0))
    P = np.array(P, np.float32); N = np.array(N, np.float32); T = np.array(T, np.float32); I = np.array(I, np.uint16)

    bins = [P.tobytes(), N.tobytes(), T.tobytes(), I.tobytes(), jpg]
    views, off = [], 0
    blob = b''
    for i, bb in enumerate(bins):
        pad = (-len(blob)) % 4; blob += b'\0' * pad
        v = {'buffer': 0, 'byteOffset': len(blob), 'byteLength': len(bb)}
        if i < 3: v['target'] = 34962
        elif i == 3: v['target'] = 34963
        views.append(v); blob += bb
    blob += b'\0' * ((-len(blob)) % 4)
    gj = {
        'asset': {'version': '2.0', 'generator': 'bake_box_wall.py'},
        'scene': 0, 'scenes': [{'nodes': [0]}], 'nodes': [{'name': 'Wall', 'mesh': 0}],
        'meshes': [{'primitives': [{'attributes': {'POSITION': 0, 'NORMAL': 1, 'TEXCOORD_0': 2}, 'indices': 3, 'material': 0}]}],
        'materials': [{'pbrMetallicRoughness': {'baseColorTexture': {'index': 0}, 'metallicFactor': 0, 'roughnessFactor': 0.92}}],
        'textures': [{'source': 0, 'sampler': 0}], 'samplers': [{'magFilter': 9729, 'minFilter': 9987}],
        'images': [{'bufferView': 4, 'mimeType': 'image/jpeg'}],
        'accessors': [
            {'bufferView': 0, 'componentType': 5126, 'count': len(P), 'type': 'VEC3', 'min': P.min(0).tolist(), 'max': P.max(0).tolist()},
            {'bufferView': 1, 'componentType': 5126, 'count': len(N), 'type': 'VEC3'},
            {'bufferView': 2, 'componentType': 5126, 'count': len(T), 'type': 'VEC2'},
            {'bufferView': 3, 'componentType': 5123, 'count': len(I), 'type': 'SCALAR'}],
        'bufferViews': views, 'buffers': [{'byteLength': len(blob)}]}
    js = json.dumps(gj, separators=(',', ':')).encode(); js += b' ' * ((-len(js)) % 4)
    glb = struct.pack('<III', 0x46546C67, 2, 12 + 8 + len(js) + 8 + len(blob))
    glb += struct.pack('<II', len(js), 0x4E4F534A) + js + struct.pack('<II', len(blob), 0x004E4942) + blob
    open(out, 'wb').write(glb)
    print(out, len(glb), 'bytes,', len(I) // 3, 'segitiga')

if __name__ == '__main__':
    main()
