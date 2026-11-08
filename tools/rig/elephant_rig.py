"""Rig gajah (dilatasi/Elephant.glb) tanpa rig + animasi "Idle".

Tulang: root, body, head (mengangguk & menoleh pelan), earL/earR (mengipas),
trunk1..trunk4 (belalai berayun & melengkung, fase berurutan ke ujung).
Bobot kulit dihitung dari bentuk model (kepala di +z, belalai menggantung di
depan wajah lalu melengkung ke belakang). Geometri, UV, dan tekstur asli
tidak diubah, jadi skala & posisi kaki di modul Dilatasi tetap sama.

Pemakaian: python3 tools/rig/elephant_rig.py SRC.glb OUT.glb
(SRC = Elephant.glb tanpa rig; skrip menolak masukan yang sudah ber-rig.)
"""
import os, sys, json, struct
sys.path.insert(0, os.path.join(os.path.dirname(__file__), '..', 'wolf-rig'))
import numpy as np
from glb_load import load

SRC, OUT = sys.argv[1], sys.argv[2]
j, binb, acc = load(SRC)
if j.get('skins'):
    sys.exit('Masukan sudah ber-rig; pakai Elephant.glb asli tanpa rig.')
pr = j['meshes'][0]['primitives'][0]
P = acc(pr['attributes']['POSITION']).astype(float)
N = acc(pr['attributes']['NORMAL']).astype(np.float32)
UV = acc(pr['attributes']['TEXCOORD_0']).astype(np.float32)
IDX = acc(pr['indices']).reshape(-1)
x, y, z = P[:, 0], P[:, 1], P[:, 2]
ax = np.abs(x)


def ss(a, b, v):
    t = np.clip((v - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


# Garis tengah belalai (dari pangkal di wajah sampai ujung yang melengkung)
TR = np.array([(0, .86, .88), (0, .66, .94), (0, .49, .90), (0, .38, .74), (0, .40, .55)], float)
B = [('root', -1, (0, 0, 0)), ('body', 0, (0, .70, -.20)),
     ('head', 1, (0, 1.0, .22)),
     ('earL', 2, (-.33, 1.05, .25)), ('earR', 2, (.33, 1.05, .25)),
     ('trunk1', 2, tuple(TR[0])), ('trunk2', 5, tuple(TR[1])),
     ('trunk3', 6, tuple(TR[2])), ('trunk4', 7, tuple(TR[3]))]
NB = len(B)
ID = {b[0]: i for i, b in enumerate(B)}
pos = lambda i: np.array(B[i][2], float)

# belalai: jarak ke garis tengah + parameter s sepanjang garis (0..4)
seg_a, seg_b = TR[:-1], TR[1:]
best_d = np.full(len(P), 1e9)
best_s = np.zeros(len(P))
for k in range(len(seg_a)):
    a, b = seg_a[k], seg_b[k]
    ab = b - a
    t = np.clip(((P - a) @ ab) / (ab @ ab), 0, 1)
    q = a + t[:, None] * ab
    dd = np.linalg.norm(P - q, axis=1)
    better = dd < best_d
    best_d[better] = dd[better]
    best_s[better] = k + t[better]
trunk = (best_d < .14) * (ax < .15) * ss(.44, .52, z) * (1 - ss(.80, .88, y))
# pangkal belalai menyatu halus dengan wajah
trunk *= np.clip(ss(0, .35, best_s) + (y < .80), 0, 1)
W = np.zeros((len(P), NB))
W[:, ID['body']] = 1
# kepala: semua bagian depan di atas kaki depan
head = np.maximum(ss(.08, .24, z) * ss(.50, .66, y), trunk)
W[:, ID['body']] -= head
W[:, ID['head']] += head
# telinga: lebar ke samping di belakang kepala
for name, sgn in (('earL', -1), ('earR', 1)):
    e = head * (np.sign(x) == sgn) * ss(.36, .50, ax) * (1 - ss(.36, .44, z))
    W[:, ID['head']] -= e
    W[:, ID[name]] += e

seg = [ID['trunk1'], ID['trunk2'], ID['trunk3'], ID['trunk4']]
tw = np.zeros((len(P), 4))
sc = np.clip(best_s, 0, 3.999)
lo = np.floor(np.clip(sc - .5, 0, 3)).astype(int)
fr = np.clip(sc - .5 - lo, 0, 1)
hi = np.minimum(lo + 1, 3)
tw[np.arange(len(P)), lo] += 1 - fr
tw[np.arange(len(P)), hi] += fr
src = W[:, ID['head']].copy()
for k in range(4):
    add = trunk * src * tw[:, k]
    W[:, ID['head']] -= add
    W[:, seg[k]] += add

W = np.clip(W, 0, None)
W /= W.sum(1, keepdims=True)
top = np.argsort(-W, 1)[:, :4]
WT = np.take_along_axis(W, top, 1)
WT /= WT.sum(1, keepdims=True)
J4 = top.astype(np.uint8)
# bobot uint8 ternormalisasi (hemat ukuran); sisa pembulatan ke bobot terbesar
W4 = np.round(WT * 255).astype(np.int32)
W4[:, 0] += 255 - W4.sum(1)
W4 = W4.astype(np.uint8)

# ---- animasi Idle (loop 4 detik) ----
T = 4.0


def qe(rx=0., ry=0., rz=0.):
    cx, sx = np.cos(rx / 2), np.sin(rx / 2)
    cy, sy = np.cos(ry / 2), np.sin(ry / 2)
    cz, sz = np.cos(rz / 2), np.sin(rz / 2)
    return np.array([sx * cy * cz - cx * sy * sz, cx * sy * cz + sx * cy * sz,
                     cx * cy * sz - sx * sy * cz, cx * cy * cz + sx * sy * sz], np.float32)


def pose(t):
    w = 2 * np.pi * t / T
    r = {b[0]: np.array([0, 0, 0, 1], np.float32) for b in B}
    r['head'] = qe(.06 * np.sin(w), .09 * np.sin(w / 2 + .4), .03 * np.sin(w / 2))
    flap = .22 * np.sin(2 * w) + .05
    r['earL'] = qe(0, flap, 0)
    r['earR'] = qe(0, -flap, 0)
    # belalai: melengkung ke depan-atas (rx negatif) & berayun ke samping
    for k, nm in enumerate(['trunk1', 'trunk2', 'trunk3', 'trunk4']):
        ph = w - .7 * k
        r[nm] = qe(-(.10 + .05 * k) * (.6 + .4 * np.sin(ph)) * (1 if k else .6),
                   0, (.07 + .04 * k) * np.sin(w / 2 - .6 * k))
    return r


# ---- tulis GLB ----
bin_ = bytearray(); views = []; accs = []


def view(d, t=None):
    while len(bin_) % 4: bin_.append(0)
    v = {'buffer': 0, 'byteOffset': len(bin_), 'byteLength': len(d)}
    if t: v['target'] = t
    bin_.extend(d); views.append(v); return len(views) - 1


def A(a, ct, typ, t=None, mm=False):
    a = np.ascontiguousarray(a)
    r = {'bufferView': view(a.tobytes(), t), 'componentType': ct, 'count': int(len(a)), 'type': typ}
    if mm: r['min'] = a.min(0).tolist(); r['max'] = a.max(0).tolist()
    accs.append(r); return len(accs) - 1


ap = A(P.astype(np.float32), 5126, 'VEC3', 34962, True)
an = A(N, 5126, 'VEC3', 34962)
au = A(UV, 5126, 'VEC2', 34962)
aj = A(J4, 5121, 'VEC4', 34962)
aw = A(W4, 5121, 'VEC4', 34962)
accs[aw]['normalized'] = True
big = IDX.max() >= 65536
ai = A(IDX.astype(np.uint32 if big else np.uint16), 5125 if big else 5123, 'SCALAR', 34963)
nodes = [{'name': 'Elephant', 'mesh': 0, 'skin': 0}]
for i, (n, p, _) in enumerate(B):
    nd = {'name': n, 'translation': (pos(i) - (pos(p) if p >= 0 else 0)).tolist()}
    kids = [c + 1 for c, (n2, p2, _) in enumerate(B) if p2 == i]
    if kids: nd['children'] = kids
    nodes.append(nd)
IBM = np.array([np.block([[np.eye(3), -pos(i)[:, None]], [np.zeros((1, 3)), np.ones((1, 1))]]).T.reshape(-1)
                for i in range(NB)], np.float32)
aibm = A(IBM, 5126, 'MAT4')
K = 48
ts = np.linspace(0, T, K + 1).astype(np.float32)
at = A(ts[:, None], 5126, 'SCALAR', None, True)
poses = [pose(float(t)) for t in ts]
samplers = []; channels = []
for i, (n, _, _) in enumerate(B):
    q = np.array([pp[n] for pp in poses], np.float32)
    if np.allclose(q, [0, 0, 0, 1]): continue
    samplers.append({'input': at, 'output': A(q, 5126, 'VEC4'), 'interpolation': 'LINEAR'})
    channels.append({'sampler': len(samplers) - 1, 'target': {'node': i + 1, 'path': 'rotation'}})
images = []
for im in j['images']:
    bv = j['bufferViews'][im['bufferView']]
    o = bv.get('byteOffset', 0)
    images.append({'bufferView': view(binb[o:o + bv['byteLength']]), 'mimeType': im['mimeType']})
gl = {'asset': {'version': '2.0', 'generator': 'Transformath elephant rigger'}, 'scene': 0,
      'scenes': [{'nodes': [0, 1]}], 'nodes': nodes,
      'meshes': [{'name': 'Elephant', 'primitives': [{'attributes': {'POSITION': ap, 'NORMAL': an, 'TEXCOORD_0': au,
                                                                     'JOINTS_0': aj, 'WEIGHTS_0': aw},
                                                      'indices': ai, 'material': 0}]}],
      'skins': [{'joints': [i + 1 for i in range(NB)], 'inverseBindMatrices': aibm, 'skeleton': 1}],
      'animations': [{'name': 'Idle', 'samplers': samplers, 'channels': channels}],
      'materials': j['materials'], 'textures': j['textures'], 'images': images,
      'samplers': j.get('samplers', [{}]), 'accessors': accs, 'bufferViews': views, 'buffers': [{'byteLength': 0}]}
while len(bin_) % 4: bin_.append(0)
gl['buffers'][0]['byteLength'] = len(bin_)
jb = json.dumps(gl, separators=(',', ':')).encode()
while len(jb) % 4: jb += b' '
out = (struct.pack('<4sII', b'glTF', 2, 12 + 8 + len(jb) + 8 + len(bin_)) + struct.pack('<I4s', len(jb), b'JSON') + jb
       + struct.pack('<I4s', len(bin_), b'BIN\x00') + bytes(bin_))
open(OUT, 'wb').write(out)
cnt = {n: int((W[:, ID[n]] > .5).sum()) for n in ID}
print('wrote', len(out), 'bytes; verts per bone', cnt)
