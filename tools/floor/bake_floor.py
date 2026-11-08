"""Bakar tekstur lantai HD dari model Meshy (tampak atas), ubin tanpa sambungan.

  python3 tools/floor/bake_floor.py GRASS.glb EARTH.glb OUT_DIR
  -> OUT_DIR/grass-floor.jpg, OUT_DIR/earth-floor.jpg (1024 px)

Model dipotret ortografis dari atas (per segitiga: warna tekstur di pusat UV
x pencahayaan Lambert), dirender 2600 px lalu diperkecil (tajam), kemudian
dibuat seamless dengan silang-pudar terhadap salinan yang digeser setengah.
Sumber: Meshy "Whispering Meadow" (rumput) & "Low Poly Earth Patch" (tanah).
"""
import io, os, sys
sys.path.insert(0, os.path.join(os.path.dirname(__file__), '..', 'wolf-rig'))
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from glb_load import load

GRASS, EARTH, OUT = sys.argv[1], sys.argv[2], sys.argv[3]
SIZE, RENDER = 1024, 2600


def bake(src, R):
    j, b, acc = load(src)
    pr = j['meshes'][0]['primitives'][0]
    P = acc(pr['attributes']['POSITION']).astype(float)
    UV = acc(pr['attributes']['TEXCOORD_0']).astype(float)
    F = acc(pr['indices']).reshape(-1, 3)
    bv = j['bufferViews'][j['images'][0]['bufferView']]
    o = bv.get('byteOffset', 0)
    T = np.array(Image.open(io.BytesIO(b[o:o + bv['byteLength']])).convert('RGB')).astype(float)
    H, W, _ = T.shape
    c = P[F].mean(1)
    keep = (np.abs(c[:, 0]) < R + .08) & (np.abs(c[:, 2]) < R + .08)
    Fk, ck = F[keep], c[keep]
    n = np.cross(P[Fk[:, 1]] - P[Fk[:, 0]], P[Fk[:, 2]] - P[Fk[:, 0]])
    n /= np.linalg.norm(n, axis=1, keepdims=True) + 1e-12
    n[n[:, 1] < 0] *= -1
    L = np.array([.35, .85, .4]); L /= np.linalg.norm(L)
    sh = .6 + .5 * np.clip(n @ L, 0, 1)
    uv = UV[Fk].mean(1)
    col = T[np.clip((uv[:, 1] * H).astype(int), 0, H - 1), np.clip((uv[:, 0] * W).astype(int), 0, W - 1)]
    col = np.clip(col * sh[:, None], 0, 255).astype(np.uint8)
    im = Image.new('RGB', (RENDER, RENDER)); d = ImageDraw.Draw(im)
    for i in np.argsort(ck[:, 1]):
        d.polygon([((P[k][0] + R) / (2 * R) * RENDER, (P[k][2] + R) / (2 * R) * RENDER) for k in Fk[i]], fill=tuple(col[i]))
    A = np.array(im.resize((SIZE, SIZE), Image.LANCZOS)).astype(float)
    Rl = np.roll(np.roll(A, SIZE // 2, 0), SIZE // 2, 1)
    x = np.linspace(-1, 1, SIZE)
    w = np.clip((1 - np.maximum(np.abs(x)[None, :], np.abs(x)[:, None])) * 3.0, 0, 1)
    w = w * w * (3 - 2 * w)
    return A * w[..., None] + Rl * (1 - w[..., None])


def soften(A, blur, amount):
    B = np.array(Image.fromarray(np.clip(A, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(blur))).astype(float)
    return A * (1 - amount) + B * amount


g = bake(GRASS, 0.62)
g = g * np.array([.84, 1.04, 1.2]) + np.array([0, 6, 4])          # hijau segar, tidak zaitun
g = soften(g, 10, .22)                                              # redam tunas terang sedikit saja
g = (g - g.reshape(-1, 3).mean(0)) * .92 + g.reshape(-1, 3).mean(0)
e = bake(EARTH, 0.55)
e = soften(e, 3, .12)
os.makedirs(OUT, exist_ok=True)
for name, A in (('grass-floor.jpg', g), ('earth-floor.jpg', e)):
    Image.fromarray(np.clip(A, 0, 255).astype(np.uint8)).save(os.path.join(OUT, name), quality=88, optimize=True)
    print(name, os.path.getsize(os.path.join(OUT, name)) // 1024, 'KB')
