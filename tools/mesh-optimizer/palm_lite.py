"""Palem ringan: batang & daun dipisah, daun disederhanakan TANPA menjaga
jahitan UV (penyederhanaan bertekstur macet di ratusan helai daun kecil),
lalu UV tiap titik baru disalin dari titik asli terdekat. Tekstur daun kelapa
berupa gradasi hijau, jadi hasilnya tetap rapi.

Pemakaian: python3 palm_lite.py SRC.glb OUT.glb DAUN_TRIS BATANG_TRIS
(mis. rotasi/Palm.glb -> 25,7 ribu segitiga menjadi ~8 ribu)
"""
import os, sys, tempfile
sys.path.insert(0, os.path.dirname(__file__))
import numpy as np
import pymeshlab
from glb_load import load
import decimate_tex as dt

SRC, OUT = sys.argv[1], sys.argv[2]
TL, TT = int(sys.argv[3]), int(sys.argv[4])
j, binb, acc = load(SRC)
pr = j['meshes'][0]['primitives'][0]
P = acc(pr['attributes']['POSITION']).astype(float)
UV = acc(pr['attributes']['TEXCOORD_0']).astype(float)
F = acc(pr['indices']).reshape(-1, 3)
P = P - np.array([(P[:, 0].min() + P[:, 0].max()) / 2, P[:, 1].min(), (P[:, 2].min() + P[:, 2].max()) / 2])
H = P[:, 1].max()

# --- pisahkan batang (dekat garis tengah, bagian bawah) dari tajuk daun ---
ys = np.linspace(0.08 * H, 0.75 * H, 24)
c = P[P[:, 1] < 0.12 * H][:, [0, 2]].mean(0)
cen = []
for yy in ys:
    s = P[np.abs(P[:, 1] - yy) < 0.02 * H][:, [0, 2]]
    s = s[np.linalg.norm(s - c, axis=1) < 0.12 * H]
    if len(s) > 5:
        c = 0.5 * c + 0.5 * s.mean(0)
    cen.append(c.copy())
cen = np.array(cen)
ct = P[F].mean(1)
cx = np.interp(ct[:, 1], ys, cen[:, 0]); cz = np.interp(ct[:, 1], ys, cen[:, 1])
r = np.hypot(ct[:, 0] - cx, ct[:, 2] - cz)
trunk = ((r < 0.065 * H) & (ct[:, 1] < 0.74 * H)) | (ct[:, 1] < 0.07 * H)


def sub(mask):
    Fm = F[mask]
    used = np.unique(Fm)
    remap = -np.ones(len(P), int); remap[used] = np.arange(len(used))
    return P[used], UV[used], remap[Fm]


def plain_decimate(Pm, UVm, Fm, target):
    ms = pymeshlab.MeshSet()
    ms.add_mesh(pymeshlab.Mesh(vertex_matrix=Pm, face_matrix=Fm))
    ms.meshing_merge_close_vertices(threshold=pymeshlab.PercentageValue(0.05))
    ms.meshing_decimation_quadric_edge_collapse(targetfacenum=int(target), qualitythr=0.3,
                                                preserveboundary=False, preservenormal=True,
                                                optimalplacement=False, planarquadric=True,
                                                autoclean=True)
    m = ms.current_mesh()
    V = m.vertex_matrix(); Fo = m.face_matrix()
    # UV: titik asli terdekat (dicari bertahap agar hemat memori)
    uv = np.zeros((len(V), 2))
    for a in range(0, len(V), 2048):
        d = ((V[a:a + 2048, None, :] - Pm[None, :, :]) ** 2).sum(-1)
        uv[a:a + 2048] = UVm[d.argmin(1)]
    return V, uv, Fo


Pc, UVc, Fc = sub(~trunk)
Pt, UVt, Ft = sub(trunk)
parts = [plain_decimate(Pc, UVc, Fc, TL)]
os.environ['KEEP_BORDER'] = '1'
parts.append(dt.decimate(Pt, UVt, Ft, TT) if len(Ft) > TT else (Pt, UVt, Ft))
PP, UU, FF, o = [], [], [], 0
for a, b, c2 in parts:
    PP.append(a); UU.append(b); FF.append(c2 + o); o += len(a)
P2 = np.vstack(PP); UV2 = np.vstack(UU); F2 = np.vstack(FF)
N2 = dt.smooth_normals(P2, F2)
n = dt.write_glb(OUT, P2, N2, UV2, F2, j, binb, 'Palm')
print('daun', len(Fc), '->', len(parts[0][2]), '| batang', len(Ft), '->', len(parts[1][2]), '| total', len(F2), 'bytes', n)
