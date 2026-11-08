#!/usr/bin/env python3
"""
Menerapkan Tema AR Terpadu Transformath ke kelima modul AR web
(app/src/main/assets/public/{bird,refleksi,translasi,rotasi,dilatasi}).

Skrip ini idempoten: aman dijalankan berulang kali, mis. setelah sebuah
modul di-build ulang dari AI Studio dan bundelnya diganti.

Yang dilakukan:
  1. Menyisipkan ../ar-theme.css (setelah CSS modul) dan ../ar-ui.js ke
     setiap index.html modul, serta menyeragamkan <meta theme-color>.
  2. Memetakan warna "identitas" bawaan tiap modul (hex arbitrer Tailwind
     seperti bg-[#FF6B6B]) ke palet Transformath, HANYA pada nilai CSS
     (selector kelas yang ter-escape seperti `\\#FF6B6B` tidak disentuh).
  3. Beberapa perbaikan kecil di bundel JS (latar gradien Rotasi, warna
     aksen 3D Dilatasi, path logo yang rusak).

Pemakaian:
    python3 tools/ar-theme/apply_ar_theme.py
"""
from __future__ import annotations

import glob
import os
import re
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
PUBLIC = os.path.join(ROOT, "app", "src", "main", "assets", "public")

THEME_COLOR = "#0a3277"
THEME_LINK = '<link rel="stylesheet" href="../ar-theme.css" data-ar-theme>'
UI_SCRIPT = '<script defer src="../ar-ui.js" data-ar-ui></script>'

# --- Pemetaan hex per modul (nilai lama -> nilai baru, huruf kecil) --------
BRAND = {
    "navy": "#0a3277",
    "navy_deep": "#06204f",
    "text": "#0a2463",
    "primary": "#155fd6",
    "primary_hover": "#0f4db5",
    "primary_dark": "#0c3e93",
    "primary_light": "#2a74e8",
    "primary_soft": "#eef5ff",
    "primary_soft2": "#b9d6ff",
    "primary_300": "#8abaff",
    "sky": "#1a94f0",
    "sky_dark": "#0b78cf",
    "sky_deeper": "#0a60a8",
    "sky_light": "#42afff",
    "accent": "#ffc233",
    "accent_soft": "#ffe38a",
    "accent_deep": "#f5a623",
    "orange": "#f59a1b",
    "orange_dark": "#e07f0b",
    "orange_deeper": "#b66310",
    "card": "#f2f7ff",
}

CSS_HEX_MAP: dict[str, dict[str, str]] = {
    # Koordinat AR (merah coral + teal)
    "bird": {
        "ff6b6b": BRAND["primary"],
        "ff5252": BRAND["primary_hover"],
        "ff8e53": BRAND["primary_light"],
        "ff7b39": BRAND["primary"],
        "e84393": BRAND["primary"],
        "4ecdc4": BRAND["sky"],
        "36b7ae": BRAND["sky_dark"],
        "00838f": BRAND["sky_deeper"],
        "00e5ff": BRAND["sky_light"],
        "e0f7fa": BRAND["primary_soft"],
        "b2ebf2": BRAND["primary_soft2"],
        "2f2f2f": BRAND["text"],
        "f4d03f": BRAND["accent"],
        "ffe66d": BRAND["accent_soft"],
        "ffb482": BRAND["primary_300"],
    },
    # Refleksi AR hanya memakai palet Tailwind -> ditangani ar-theme.css
    "refleksi": {},
    # Rotasi AR (hijau hutan + biru material + oranye)
    "rotasi": {
        "2d5a27": BRAND["navy"],
        "1b3a17": BRAND["navy_deep"],
        "4caf50": BRAND["primary"],
        "43a047": BRAND["primary_hover"],
        "388e3c": BRAND["primary_dark"],
        "81c784": BRAND["primary_300"],
        "2196f3": BRAND["sky"],
        "1976d2": BRAND["sky_dark"],
        "ffc107": BRAND["accent"],
        "ff5722": BRAND["orange"],
        "e64a19": BRAND["orange_dark"],
    },
    # Dilatasi AR (hitam kehijauan + cyan neon)
    "dilatasi": {
        "07090e": "#061433",
        "050806": "#061433",
        "0a120e": "#0a1f4d",
        "0e1a0f": "#0a1f4d",
        "00f2ff": "#4fb3ff",
        "00f0ff": "#4fb3ff",
    },
    # Translasi AR (hijau daun + coklat tanah + oranye)
    "translasi": {
        "2d5a27": BRAND["navy"],
        "1b5e20": BRAND["navy"],
        "4caf50": BRAND["primary"],
        "43a047": BRAND["primary_hover"],
        "388e3c": BRAND["primary_dark"],
        "5d4037": BRAND["text"],
        "4e342e": BRAND["text"],
        "3e2723": BRAND["navy_deep"],
        "03a9f4": BRAND["sky"],
        "039be5": BRAND["sky_dark"],
        "0288d1": BRAND["sky_deeper"],
        "ff9800": BRAND["accent_deep"],
        "f57c00": BRAND["orange_dark"],
        "e65100": BRAND["orange_deeper"],
        "d97706": BRAND["orange_dark"],
        "ffe0b2": BRAND["accent_soft"],
        "fdf2e9": BRAND["card"],
    },
}

# rgba() dengan warna identitas lama (dipakai pada bayangan/glow)
CSS_RGBA_MAP: dict[str, dict[str, str]] = {
    "bird": {"255,107,107": "21,95,214", "78,205,196": "26,148,240"},
    "dilatasi": {"0,242,255": "79,179,255", "0,240,255": "79,179,255"},
    "rotasi": {"76,175,80": "21,95,214", "45,90,39": "10,50,119"},
    "translasi": {"76,175,80": "21,95,214"},
    "refleksi": {},
}

# Penggantian literal di bundel JS: (modul, glob, lama, baru)
JS_REPLACEMENTS = [
    # Latar halaman Rotasi: gradien hijau-teal -> gradien langit Transformath
    ("rotasi", "assets/index-*.js",
     "linear-gradient(180deg, #4DB6AC 0%, #2D5A27 100%)",
     "linear-gradient(180deg, #8CC8FF 0%, #155FD6 100%)"),
    # Aksen 3D Dilatasi (garis/label grid) mengikuti warna aksen tema
    ("dilatasi", "assets/index-*.js", 'color:"#00f2ff"', 'color:"#4fb3ff"'),
    ('dilatasi', "assets/index-*.js", '"#60a5fa":"#00f2ff"', '"#60a5fa":"#4fb3ff"'),
    # Logo Dilatasi memakai path absolut -> relatif terhadap modul
    ("dilatasi", "assets/index-*.js", 'src:"/logo-d.svg"', 'src:"./logo-d.svg"'),
    # Logo Translasi menunjuk file yang tidak ikut dibundel -> ikon SVG yang ada
    ("translasi", "main-*.js", '"pwa-192x192.png"', '"icon.svg"'),
]


# --- Pencatatan riwayat pengerjaan (offline, disimpan di aplikasi Android) ---
# Setiap jawaban siswa dilaporkan ke window.__arRecord (ar-polyfill.js) yang
# meneruskannya ke AndroidBridge.recordProgress -> disimpan di perangkat.
# Modul Koordinat sebelumnya mengirim skor ke Firebase (database online);
# kini diganti pencatatan lokal sehingga aplikasi 100% offline.
HISTORY_HOOKS = [
    ("bird", "assets/index-*.js",
     'Un>=oe&&rue(Hce(hue,"scores"),{username:"anon",score:Vn,difficulty:Se,timestamp:Date.now()}).catch(Tr=>kpe(Tr,"create","scores"))',
     '(window.__arRecord&&window.__arRecord({module:"bird",level:Un,totalLevels:oe,correct:!!Zt,score:Vn,points:Ee,difficulty:Se,'
     'answer:"("+de+", "+Le+")",expected:"("+F.x+", "+(-F.z)+")",completed:Un>=oe}))'),
    ("refleksi", "assets/index-D*.js",
     "const Ue=ge===K.targets.length;X(ge),O(Ue),L(!0),",
     "const Ue=ge===K.targets.length;window.__arRecord&&window.__arRecord({module:\"refleksi\",level:y+1,totalLevels:se,"
     "levelTitle:K.title||\"\",correct:Ue,score:ge,maxScore:K.targets.length,completed:Ue&&y>=se-1});X(ge),O(Ue),L(!0),"),
    ("rotasi", "assets/index-*.js",
     'e("animating");const Y=a===t.correctAngle;d(Y),',
     'e("animating");const Y=a===t.correctAngle;window.__arRecord&&window.__arRecord({module:"rotasi",level:t.id,correct:Y,'
     'answer:a+"\\u00b0",expected:t.correctAngle+"\\u00b0"});d(Y),'),
    ("dilatasi", "assets/index-*.js",
     "?(m(\"correct\"),B(ze=>ze+20),e(d.k)):m(\"incorrect\")},Et=",
     "?(window.__arRecord&&window.__arRecord({module:\"dilatasi\",level:w,totalLevels:5,correct:!0,points:20,expected:\"k = \"+d.k,completed:w>=5}),"
     "m(\"correct\"),B(ze=>ze+20),e(d.k)):(window.__arRecord&&window.__arRecord({module:\"dilatasi\",level:w,totalLevels:5,correct:!1,"
     "expected:\"k = \"+d.k}),m(\"incorrect\"))},Et="),
    ("translasi", "main-*.js",
     "submitAnswer(){this.showFeedback=!1,",
     "submitAnswer(){try{const _t=this.game.targetVector(),_ok=this.localA===_t.a&&this.localB===_t.b;"
     "window.__arRecord&&window.__arRecord({module:\"translasi\",level:this.game.playedBirds()+1,totalLevels:this.game.maxBirds,"
     "correct:_ok,score:this.game.savedBirds()+(_ok?1:0),answer:\"T(\"+this.localA+\", \"+this.localB+\")\","
     "expected:\"T(\"+_t.a+\", \"+_t.b+\")\",completed:this.game.playedBirds()+1>=this.game.maxBirds})}catch(_e){}this.showFeedback=!1,"),
]

MODULES = ["bird", "refleksi", "translasi", "rotasi", "dilatasi"]


def remap_css(text: str, hex_map: dict[str, str], rgba_map: dict[str, str]) -> tuple[str, int]:
    count = 0
    for old, new in hex_map.items():
        # Cocokkan #rrggbb atau #rrggbbaa, bukan bagian dari selector ter-escape (\#)
        pattern = re.compile(r"(?<!\\)#" + old + r"([0-9a-f]{2})?(?![0-9a-f])", re.I)

        def repl(m: re.Match[str]) -> str:
            return new + (m.group(1) or "")

        text, n = pattern.subn(repl, text)
        count += n
    for old, new in rgba_map.items():
        parts = old.split(",")
        pattern = re.compile(
            r"(rgba?\(\s*)" + r"\s*,\s*".join(parts) + r"(?=\s*[,)])", re.I
        )
        text, n = pattern.subn(lambda m: m.group(1) + new, text)
        # Juga bentuk ber-spasi: rgb(255 107 107 / .4)
        pattern2 = re.compile(r"(rgba?\(\s*)" + r"\s+".join(parts) + r"(?=\s*/)", re.I)
        text, n2 = pattern2.subn(lambda m: m.group(1) + new.replace(",", " "), text)
        count += n + n2
    return text, count


def patch_index_html(module: str) -> None:
    path = os.path.join(PUBLIC, module, "index.html")
    with open(path, encoding="utf-8") as fh:
        html = fh.read()
    original = html

    if "data-ar-theme" not in html:
        # Letakkan tepat sebelum </head> agar dimuat SETELAH CSS modul
        html = html.replace("</head>", f"  {THEME_LINK}\n  {UI_SCRIPT}\n</head>", 1)
    elif "data-ar-ui" not in html:
        html = html.replace(THEME_LINK, f"{THEME_LINK}\n  {UI_SCRIPT}", 1)

    html, n = re.subn(
        r'<meta name="theme-color" content="[^"]*"\s*/?>',
        f'<meta name="theme-color" content="{THEME_COLOR}">',
        html,
    )
    if n == 0:
        html = html.replace(
            "</head>", f'  <meta name="theme-color" content="{THEME_COLOR}">\n</head>', 1
        )

    if html != original:
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(html)
    print(f"[html] {module}/index.html {'diperbarui' if html != original else 'sudah sesuai'}")


def patch_css(module: str) -> None:
    files = glob.glob(os.path.join(PUBLIC, module, "assets", "*.css")) + glob.glob(
        os.path.join(PUBLIC, module, "styles-*.css")
    )
    for path in files:
        with open(path, encoding="utf-8") as fh:
            css = fh.read()
        new_css, n = remap_css(css, CSS_HEX_MAP.get(module, {}), CSS_RGBA_MAP.get(module, {}))
        if new_css != css:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(new_css)
        print(f"[css]  {os.path.relpath(path, PUBLIC)}: {n} warna dipetakan")


def patch_js() -> None:
    for module, pattern, old, new in JS_REPLACEMENTS:
        for path in glob.glob(os.path.join(PUBLIC, module, pattern)):
            with open(path, encoding="utf-8") as fh:
                js = fh.read()
            n = js.count(old)
            if n:
                js = js.replace(old, new)
                with open(path, "w", encoding="utf-8") as fh:
                    fh.write(js)
            print(f"[js]   {os.path.relpath(path, PUBLIC)}: {old[:40]!r} x{n}")


def patch_history_hooks() -> None:
    for module, pattern, old, new in HISTORY_HOOKS:
        for path in glob.glob(os.path.join(PUBLIC, module, pattern)):
            with open(path, encoding="utf-8") as fh:
                js = fh.read()
            if "__arRecord" in js and old not in js:
                print(f"[hist] {os.path.relpath(path, PUBLIC)}: sudah terpasang")
                continue
            n = js.count(old)
            if n == 1:
                js = js.replace(old, new)
                with open(path, "w", encoding="utf-8") as fh:
                    fh.write(js)
                print(f"[hist] {os.path.relpath(path, PUBLIC)}: hook riwayat dipasang")
            else:
                print(f"[hist] {os.path.relpath(path, PUBLIC)}: PERINGATAN pola ditemukan {n}x", file=sys.stderr)


def strip_online_fonts(module: str) -> None:
    """Hapus @font-face yang mengunduh font dari internet (aplikasi offline)."""
    files = [os.path.join(PUBLIC, module, f) for f in ("index.html", "index.csr.html")]
    files += glob.glob(os.path.join(PUBLIC, module, "styles-*.css"))
    for path in files:
        if not os.path.exists(path):
            continue
        with open(path, encoding="utf-8") as fh:
            text = fh.read()
        new, n = re.subn(r"@font-face\{[^{}]*https://fonts\.gstatic\.com[^{}]*\}", "", text)
        new = re.sub(r'<link[^>]+fonts\.(googleapis|gstatic)\.com[^>]*>', "", new)
        if new != text:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(new)
        print(f"[font] {os.path.relpath(path, PUBLIC)}: {n} font online dihapus")


def main() -> int:
    for asset in ("ar-theme.css", "ar-ui.js"):
        if not os.path.exists(os.path.join(PUBLIC, asset)):
            print(f"File {asset} tidak ditemukan di {PUBLIC}", file=sys.stderr)
            return 1
    for module in MODULES:
        patch_index_html(module)
        patch_css(module)
        strip_online_fonts(module)
    patch_js()
    patch_history_hooks()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
