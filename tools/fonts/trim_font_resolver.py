"""Pangkas data unicode-font-resolver (font teks 3D troika) agar APK kecil.

Hasil rekaman permintaan di kelima modul: hanya font `latin` sans-serif
(bobot 100/400/700 + italic 700) yang dipakai. Agar tetap aman untuk simbol
lain, dipertahankan aksara latin, latin-ext, greek, math, symbols, symbols-2
dengan varian sans-serif normal 100/400/700 dan italic 400/700 saja.

- font-files/: varian lain (monospace, serif, bobot lain) dihapus;
- font-meta/: hanya meta untuk aksara di atas, `typeforms` disesuaikan dengan
  file yang tersisa (troika memilih bobot terdekat);
- codepoint-index/: setiap blok tetap ada, tetapi nama font yang tidak
  dibundel dihapus dari petanya, jadi troika tidak pernah meminta file yang
  tidak ada (karakter lain cukup tidak tergambar, adegan tetap jalan).

Idempoten. Pemakaian: python3 tools/fonts/trim_font_resolver.py
"""
import glob, json, os

ROOT = os.path.join(os.path.dirname(__file__), '..', '..', 'app', 'src', 'main', 'assets',
                    'public', 'fonts', 'unicode-font-resolver')
KEEP_FONTS = ['latin', 'latin-ext', 'greek', 'math', 'symbols', 'symbols-2']
KEEP_FORMS = {('sans-serif', 'normal'): {100, 400, 700}, ('sans-serif', 'italic'): {400, 700}}

removed = 0
# 1) file font
for d in glob.glob(os.path.join(ROOT, 'font-files', '*')):
    if not os.path.isdir(d):
        continue
    name = os.path.basename(d)
    for f in glob.glob(os.path.join(d, '*.woff*')):
        fam, style, weight = os.path.basename(f).split('.')[:3]
        if name not in KEEP_FONTS or int(weight) not in KEEP_FORMS.get((fam, style), set()):
            os.remove(f); removed += 1
    if not os.listdir(d):
        os.rmdir(d)
# 2) meta
for f in glob.glob(os.path.join(ROOT, 'font-meta', '*.json')):
    name = os.path.basename(f)[:-5]
    if name not in KEEP_FONTS:
        os.remove(f); removed += 1
        continue
    ver, meta = json.load(open(f))
    forms = {}
    for fam, styles in meta.get('typeforms', {}).items():
        for style in styles:
            ws = sorted(w for w in styles[style]
                        if os.path.exists(os.path.join(ROOT, 'font-files', name, f'{fam}.{style}.{w}.woff')))
            if ws:
                forms.setdefault(fam, {})[style] = ws
    meta['typeforms'] = forms
    json.dump([ver, meta], open(f, 'w'), separators=(',', ':'))
# 3) indeks titik kode
for f in glob.glob(os.path.join(ROOT, 'codepoint-index', 'plane*', '*.json')):
    ver, langs = json.load(open(f))
    out = {}
    for lang, fonts in langs.items():
        kept = {k: v for k, v in fonts.items() if k in KEEP_FONTS}
        if kept:
            out[lang] = kept
    if not out:
        out = {'.*': {}}
    json.dump([ver, out], open(f, 'w'), separators=(',', ':'))
print('dihapus', removed, 'file')
