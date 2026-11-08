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

# --- Perapian desain aset 3D (Refleksi & Translasi) ---
SKY_TEX = ('this.__skyTex||(this.__skyTex=(()=>{const c=document.createElement("canvas");c.width=4;c.height=256;'
           'const g=c.getContext("2d"),gr=g.createLinearGradient(0,0,0,256);gr.addColorStop(0,"#4f9bff");'
           'gr.addColorStop(.5,"#a9d3ff");gr.addColorStop(1,"#e6f1ff");g.fillStyle=gr;g.fillRect(0,0,4,256);'
           'const t=new fu(c);t.colorSpace="srgb";return t})())')
ASSET_POLISH = [
    # ===== Refleksi =====
    # Kamera dibingkai ke gerbang (sebelumnya objek kecil di bawah layar)
    ("refleksi", "assets/index-D*.js",
     "camera:{position:[0,2.2,4.2],fov:50,near:.01,far:100}",
     "camera:{position:[0,-.02,4.8],fov:50,near:.01,far:100}"),
    ("refleksi", "assets/index-D*.js",
     "uq,{makeDefault:!0,minDistance:1,",
     "uq,{makeDefault:!0,target:[0,-1.02,0],minDistance:.7,"),
    # Latar & cahaya bernuansa navy Transformath
    ("refleksi", "assets/index-D*.js", '"#0f172a"', '"#0a1f4d"'),
    ("refleksi", "assets/index-D*.js",
     'directionalLight",{position:[4,8,4],intensity:1.5,',
     'directionalLight",{position:[4,8,4],intensity:1.9,'),
    ("refleksi", "assets/index-D*.js",
     'gridHelper",{args:[20,20,"#334155","#1e293b"]',
     'gridHelper",{args:[20,20,"#3f7ae0","#1b3f86"]'),
    ("refleksi", "assets/index-D*.js",
     'meshBasicMaterial",{color:"#475569",transparent:!0,opacity:.25',
     'meshBasicMaterial",{color:"#7fcbff",transparent:!0,opacity:.22'),
    # Warna gerbang tiap tingkat dari palet Transformath
    # Gerbang desa: warna bata/batu tiap tingkat
    ("refleksi", "assets/index-D*.js", 'themeColor:"#3b82f6"', 'themeColor:"#b4553a"'),
    ("refleksi", "assets/index-D*.js", 'themeColor:"#10b981"', 'themeColor:"#9c8f7d"'),
    ("refleksi", "assets/index-D*.js", 'themeColor:"#8b5cf6"', 'themeColor:"#c08a4f"'),
    ("refleksi", "assets/index-D*.js", 'themeColor:"#ec4899"', 'themeColor:"#8e4b32"'),
    ("refleksi", "assets/index-D*.js", 'themeColor:"#f59e0b"', 'themeColor:"#7d8a72"'),
    ("refleksi", "assets/index-D*.js", 'themeColor:"#2a74e8"', 'themeColor:"#b4553a"'),
    ("refleksi", "assets/index-D*.js", 'themeColor:"#1a94f0"', 'themeColor:"#9c8f7d"'),
    ("refleksi", "assets/index-D*.js", 'themeColor:"#5596f5"', 'themeColor:"#c08a4f"'),
    ("refleksi", "assets/index-D*.js", 'themeColor:"#0f4db5"', 'themeColor:"#8e4b32"'),
    ("refleksi", "assets/index-D*.js", 'themeColor:"#f5a623"', 'themeColor:"#7d8a72"'),
    # Balok kayu (bukan emas) & pintu kayu (bukan inti energi)
    ("refleksi", "assets/index-D*.js", 'color:"#fbbf24",metalness:.8,roughness:.2', 'color:"#6b4226",metalness:0,roughness:.8'),
    ("refleksi", "assets/index-D*.js", '"#60a5fa":"#34d399"', '"#8b5a2b":"#8b5a2b"'),
    ("refleksi", "assets/index-D*.js", '"#3b82f6":"#10b981"', '"#2a1708":"#2a1708"'),
    ("refleksi", "assets/index-D*.js", '"#7fcbff"', '"#d6ecff"'),
    # Gerbang bayangan sebelum dijawab: kaca biru muda (bukan merah "salah")
    ("refleksi", "assets/index-D*.js",
     'color:t||r&&s?"#10b981":"#f43f5e"',
     'color:t||r&&s?"#10b981":"#7fcbff"'),
    # Judul melayang sedikit lebih kecil agar tidak terpotong di layar HP
    ("refleksi", "assets/index-D*.js", '_l,{fontSize:.5,color:h?"#ef4444"', '_l,{fontSize:.4,color:h?"#ef4444"'),
    # Label 3D yang berulang (judul melayang & papan "Cermin: ...") disembunyikan;
    # informasinya sudah ada di panel soal & kartu Cermin -> tampilan lebih bersih
    ("refleksi", "assets/index-D*.js",
     "q.jsxDEV(pq,{speed:2,rotationIntensity:.1,floatIntensity:.5,position:[0,5,0]",
     "!1&&q.jsxDEV(pq,{speed:2,rotationIntensity:.1,floatIntensity:.5,position:[0,5,0]"),
    ("refleksi", "assets/index-D*.js",
     '{color:"#0a1f4d",transparent:!0,opacity:.88}',
     '{color:"#0a1f4d",transparent:!0,opacity:0,visible:!1}'),
    ("refleksi", "assets/index-D*.js",
     'q.jsxDEV(_l,{fontSize:.25,color:t.color,outlineWidth:.025,outlineColor:"#000000",anchorX:"center",anchorY:"middle",children:t.fullTitle}',
     '!1&&q.jsxDEV(_l,{fontSize:.25,color:t.color,outlineWidth:.025,outlineColor:"#000000",anchorX:"center",anchorY:"middle",children:t.fullTitle}'),
    ("refleksi", "assets/index-D*.js",
     'q.jsxDEV(_l,{fontSize:.24,color:t.color,outlineWidth:.025,outlineColor:"#000000",anchorX:"center",anchorY:"middle",children:t.fullTitle}',
     '!1&&q.jsxDEV(_l,{fontSize:.24,color:t.color,outlineWidth:.025,outlineColor:"#000000",anchorX:"center",anchorY:"middle",children:t.fullTitle}'),
    # Gerbang bayangan yang benar berwarna sama dengan gerbang asli (cermin)
    ("refleksi", "assets/index-D*.js",
     'color:t||r&&s?"#10b981":"#d6ecff"',
     'color:t||r&&s?(((C=i.objectConfig)==null?void 0:C.themeColor)||"#b4553a"):"#d6ecff"'),

    # ===== Tampilan awal seragam (seluruh area main terlihat, seperti Translasi) =====
    ("bird", "assets/index-*.js", "camera:{position:[0,5,10],fov:50}", "camera:{position:[0,15,17],fov:50}"),
    ("bird", "assets/index-*.js",
     "defPose=arNow?{x:0,y:.22,s:.58}:{x:0,y:0,s:1}",
     "defPose=arNow?{x:0,y:.22,s:.58}:{x:0,y:-.6,s:.44}"),
    ("dilatasi", "assets/index-*.js", "camera:{position:[0,2,8],fov:50}", "camera:{position:[3.5,15,15.5],fov:50}"),
    ("dilatasi", "assets/index-*.js",
     "autoRotateSpeed:.5,maxPolarAngle:Math.PI/2-.1}",
     "autoRotateSpeed:.5,maxPolarAngle:Math.PI/2-.1,target:[3.5,-2.2,-3.5]}"),
    ("rotasi", "assets/index-*.js", "camera:{position:[0,1.2,2.5],fov:40}", "camera:{position:[0,1.45,3.05],fov:40}"),
    ("translasi", "main-*.js", "this.camera.position.set(0,.35,.45)", "this.camera.position.set(0,.4,.53)"),

    # ===== Koordinat: hilangkan grid tak terbatas di cakrawala (tampilan bersih) =====
    ("bird", "assets/index-*.js",
     "K.jsxDEV(Lne,{position:[0,-.3+.004,0],infiniteGrid:!0",
     "!1&&K.jsxDEV(Lne,{position:[0,-.3+.004,0],infiniteGrid:!0"),
    ("bird", "assets/index-*.js", "!isAr&&K.jsxDEV(ere,{sunP", "!1&&K.jsxDEV(ere,{sunP"),
    # ===== Refleksi: lantai tanah & langit cerah seperti modul lain =====
    ("refleksi", "assets/index-D*.js",
     'meshStandardMaterial",{color:"#0a1f4d",roughness:.8,metalness:.2,transparent:!!u',
     'meshStandardMaterial",{color:"#8a6240",roughness:.95,metalness:0,transparent:!!u'),
    ("refleksi", "assets/index-D*.js",
     'meshBasicMaterial",{color:"#3b82f6",transparent:!0,opacity:.15,depthWrite:!1,side:ds}',
     'meshBasicMaterial",{color:"#b08a5e",transparent:!0,opacity:.45,depthWrite:!1,side:ds}'),
    ("refleksi", "assets/index-D*.js",
     'gridHelper",{args:[20,20,"#3f7ae0","#1b3f86"]',
     'gridHelper",{args:[20,20,"#5b3d24","#73553a"]'),
    ("refleksi", "assets/index-D*.js", '"color",{attach:"background",args:["#0a1f4d"]}', '"color",{attach:"background",args:["#a9d3ff"]}'),
    ("refleksi", "assets/index-D*.js", 'T.background=new no("#0a1f4d")', 'T.background=new no("#a9d3ff")'),
    ("refleksi", "assets/index-D*.js",
     'hemisphereLight",{intensity:.7,color:"#93c5fd",groundColor:"#0a1f4d"}',
     'hemisphereLight",{intensity:.8,color:"#dbeeff",groundColor:"#8a6240"}'),


    # ===== Lingkungan menyatu (papan koordinat + sekeliling) =====
    # Koordinat: tanah luas berwarna sama di bawah terrain (disembunyikan saat kamera AR)
    # (versi lama tanpa key pada anak-anaknya -> diberi key, agar entri berikut tetap idempoten)
    ("bird", "assets/index-*.js",
     'children:[K.jsxDEV("circleGeometry",{args:[400,48]}),K.jsxDEV("meshStandardMaterial",{color:"#8B5A2B",roughness:.9})]},"arGround"),',
     'children:[K.jsxDEV("circleGeometry",{args:[400,48]},"g"),K.jsxDEV("meshStandardMaterial",{color:"#8B5A2B",roughness:.9},"m")]},"arGround"),'),
    ("bird", "assets/index-*.js",
     'return y.computeVertexNormals(),y},[r,e,f,h]);return K.jsxDEV("group",{children:[',
     'return y.computeVertexNormals(),y},[r,e,f,h]);return K.jsxDEV("group",{children:[!(cam||window.__arCameraActive||window.location.search.includes("marker=1"))&&K.jsxDEV("mesh",{rotation:[-Math.PI/2,0,0],position:[0,-.34,0],children:[K.jsxDEV("circleGeometry",{args:[400,48]},"g"),K.jsxDEV("meshStandardMaterial",{color:"#8B5A2B",roughness:.9},"m")]},"arGround"),'),
    # Dilatasi: tanah dasar diperluas hingga cakrawala & warna kuadran dilembutkan
    ("dilatasi", "assets/index-*.js", 'planeGeometry",{args:[30,30]}', 'planeGeometry",{args:[800,800]}'),
    ("dilatasi", "assets/index-*.js",
     'meshBasicMaterial",{color:"#4fb3ff",transparent:!0,opacity:.12',
     'meshBasicMaterial",{color:"#4fb3ff",transparent:!0,opacity:.04'),
    # Translasi: tanah luas di sekitar papan (disembunyikan saat AR)
    ("translasi", "main-*.js",
     "s.rotation.x=-Math.PI/2,this.gameBoard.add(s);",
     "s.rotation.x=-Math.PI/2,this.gameBoard.add(s);{let _gd=new re(new zs(30,30),new Ke({color:9068864,roughness:.95}));_gd.rotation.x=-Math.PI/2,_gd.position.y=-.004,this.__arGd=_gd,this.gameBoard.add(_gd)}"),
    ("translasi", "main-*.js",
     "ngZone.runOutsideAngular(()=>{if(this.controls.update(),",
     "ngZone.runOutsideAngular(()=>{if(this.__arGd&&(this.__arGd.visible=!this.isAR&&!window.__arCameraActive),this.controls.update(),"),


    # Translasi: papan koordinat menyatu dengan tanah (tanpa bingkai biru tegas)
    ("translasi", "main-*.js", "new Ke({color:1007541,roughness:.6})", "new Ke({color:9068864,roughness:.95})"),
    ("translasi", "main-*.js",
     "new Ke({color:16447213,emissive:16447213,emissiveIntensity:.28,roughness:.85})",
     "new Ke({color:12886650,emissive:12886650,emissiveIntensity:.12,roughness:.95})"),
    ("translasi", "main-*.js", "new wu(o,10,1400790,10073562)", "new wu(o,10,7032627,7032627)"),
    # Translasi: papan menyatu dengan tanah seperti Dilatasi (tanpa alas krem,
    # garis kisi cokelat tua yang samar)
    ("translasi", "main-*.js",
     "new Ke({color:12886650,emissive:12886650,emissiveIntensity:.12,roughness:.95})",
     "new Ke({color:9068864,roughness:.95})"),
    ("translasi", "main-*.js", "new wu(o,10,7032627,7032627)", "new wu(o,10,4140825,4140825)"),
    # Dilatasi: tanah lebih cerah (sama nuansa dengan modul lain), grid lembut
    ("dilatasi", "assets/index-*.js", 'color:"#4b3621",roughness:.9', 'color:"#7a5a3a",roughness:.95'),
    ("dilatasi", "assets/index-*.js", 'color:"#4d331e",roughness:.95', 'color:"#7a5a3a",roughness:.97'),
    ("dilatasi", "assets/index-*.js", 'cellColor:"#333333"', 'cellColor:"#5e4329"'),
    ("dilatasi", "assets/index-*.js", 'sectionColor:"#555555"', 'sectionColor:"#5e4329"'),

    # ===== Translasi =====
    # Langit gradasi biru Transformath
    ("translasi", "main-*.js", "this.scene.background=new He(8900331)", "this.scene.background=" + SKY_TEX),
    # Tanah lebih hangat
    ("translasi", "main-*.js",
     "new re(t,new Ke({color:6636321,roughness:.9}))",
     "new re(t,new Ke({color:9068864,roughness:.95}))"),
    # Papan koordinat krem berbingkai biru + grid lembut
    ("translasi", "main-*.js",
     "let o=10*this.WORLD_SCALE,a=new wu(o,10,0,11184810);a.position.y=.005,this.gameBoard.add(a);",
     "let o=10*this.WORLD_SCALE,a=new wu(o,10,1400790,10073562);a.position.y=.005,this.gameBoard.add(a);"
     "{let _fr=new re(new zs(o*1.1,o*1.1),new Ke({color:1007541,roughness:.6}));_fr.rotation.x=-Math.PI/2,_fr.position.y=.0025,this.gameBoard.add(_fr);"
     "let _bd=new re(new zs(o*1.03,o*1.03),new Ke({color:16447213,emissive:16447213,emissiveIntensity:.28,roughness:.85}));_bd.rotation.x=-Math.PI/2,_bd.position.y=.0035,this.gameBoard.add(_bd)}"),
    # Sumbu tebal: X merah, Y (maju/mundur) biru
    ("translasi", "main-*.js",
     "this.gameBoard.add(new Er(u,c)),this.gameBoard.add(new Er(d,c));",
     "this.gameBoard.add(new Er(u,c)),this.gameBoard.add(new Er(d,c));"
     "{let _ax=new re(new zs(2*l,.0028),new En({color:14427686}));_ax.rotation.x=-Math.PI/2,_ax.position.y=.0058,this.gameBoard.add(_ax);"
     "let _az=new re(new zs(.0028,2*l),new En({color:1400790}));_az.rotation.x=-Math.PI/2,_az.position.y=.0058,this.gameBoard.add(_az)}"),
    ("translasi", "main-*.js", "c=new cs({color:0}),u=new zt()", "c=new cs({color:1400790}),u=new zt()"),
    # Titik asal (0,0): bola kuning kecil, bukan bola merah besar
    ("translasi", "main-*.js",
     "let f=new re(new xi(.01,16,16),new En({color:16711680}));",
     "let f=new re(new xi(.0055,16,16),new Ke({color:16761395,emissive:16761395,emissiveIntensity:.35,roughness:.4}));"),
]

# --- Karakter manusia (pekerja) di modul Refleksi ---
# Sebelumnya: kotak biru + bola kuning yang membelakangi kamera (tanpa wajah)
# dan berdiri di tengah menutupi label titik. Diganti pekerja berhelm
# proyek, rompi keselamatan, wajah, tangan, sepatu, dan bayangan.
REFLEKSI_BUILDER_JSX = (
    'q.jsxDEV("group",{ref:e,position:[2.8,0,4.6],children:(()=>{'
    'const J=(t,p,k)=>q.jsxDEV(t,p,k,!0),'
    'M=(g,a,pos,mat,x)=>J("mesh",Object.assign({position:pos,children:[J(g,{args:a}),J(mat.basic?"meshBasicMaterial":"meshStandardMaterial",mat.p)]},x||{})),'
    'S={color:"#f2c29b",roughness:.75},'
    'SH={color:"#2a74e8",roughness:.7},'
    'arm=(side,ref)=>J("group",{ref:ref,position:[side*.37,1.13,0],children:['
    'M("capsuleGeometry",[.085,.24,4,10],[0,-.19,0],{p:SH}),'
    'M("sphereGeometry",[.075,12,12],[0,-.42,.01],{p:S})]});'
    'return J("group",{scale:1.3,children:['
    'M("circleGeometry",[.42,24],[0,.012,0],{basic:1,p:{color:"#000000",transparent:!0,opacity:.28,depthWrite:!1}},{rotation:[-Math.PI/2,0,0]}),'
    'M("boxGeometry",[.2,.13,.32],[-.13,.065,.04],{p:{color:"#5b3a1e",roughness:.8}}),'
    'M("boxGeometry",[.2,.13,.32],[.13,.065,.04],{p:{color:"#5b3a1e",roughness:.8}}),'
    'M("boxGeometry",[.19,.44,.22],[-.12,.35,0],{p:{color:"#1f3a6e",roughness:.8}}),'
    'M("boxGeometry",[.19,.44,.22],[.12,.35,0],{p:{color:"#1f3a6e",roughness:.8}}),'
    'M("boxGeometry",[.5,.07,.3],[0,.6,0],{p:{color:"#3d2b1a",roughness:.6}}),'
    'M("capsuleGeometry",[.25,.32,4,14],[0,.88,0],{p:SH},{scale:[1,1,.72]}),'
    'M("boxGeometry",[.54,.46,.4],[0,.86,0],{p:{color:"#ff8a1f",roughness:.55}}),'
    'M("boxGeometry",[.56,.045,.42],[0,.76,0],{p:{color:"#eef5ff",emissive:"#cfe4ff",emissiveIntensity:.35,roughness:.3}}),'
    'M("boxGeometry",[.56,.045,.42],[0,.94,0],{p:{color:"#eef5ff",emissive:"#cfe4ff",emissiveIntensity:.35,roughness:.3}}),'
    'M("cylinderGeometry",[.075,.085,.12,12],[0,1.18,0],{p:S}),'
    'M("sphereGeometry",[.235,24,20],[0,1.42,0],{p:S}),'
    'M("sphereGeometry",[.034,10,10],[-.085,1.45,.205],{p:{color:"#1b1b1b",roughness:.2}}),'
    'M("sphereGeometry",[.034,10,10],[.085,1.45,.205],{p:{color:"#1b1b1b",roughness:.2}}),'
    'M("sphereGeometry",[.011,8,8],[-.075,1.462,.236],{basic:1,p:{color:"#ffffff"}}),'
    'M("sphereGeometry",[.011,8,8],[.095,1.462,.236],{basic:1,p:{color:"#ffffff"}}),'
    'M("sphereGeometry",[.032,10,10],[0,1.4,.235],{p:{color:"#e8b08a",roughness:.7}}),'
    'M("torusGeometry",[.055,.012,8,16,Math.PI],[0,1.345,.205],{p:{color:"#8a3b2e",roughness:.6}},{rotation:[.15,0,Math.PI]}),'
    'M("sphereGeometry",[.03,8,8],[-.135,1.37,.18],{basic:1,p:{color:"#f59a8a",transparent:!0,opacity:.6}}),'
    'M("sphereGeometry",[.03,8,8],[.135,1.37,.18],{basic:1,p:{color:"#f59a8a",transparent:!0,opacity:.6}}),'
    'M("sphereGeometry",[.25,24,14,0,Math.PI*2,0,Math.PI/2],[0,1.5,-.01],{p:{color:"#ffc233",roughness:.35,metalness:.1}}),'
    'M("cylinderGeometry",[.31,.31,.025,28],[0,1.51,.03],{p:{color:"#ffc233",roughness:.35,metalness:.1}}),'
    'M("boxGeometry",[.06,.05,.46],[0,1.72,-.01],{p:{color:"#f5a623",roughness:.4}}),'
    'arm(-1,t),arm(1,i),'
    'd&&J("group",{position:[0,.85,-.3],children:['
    'M("cylinderGeometry",[.1,.1,.5,10],[-.15,0,0],{p:{color:"#475a7c",metalness:.6,roughness:.35}}),'
    'M("cylinderGeometry",[.1,.1,.5,10],[.15,0,0],{p:{color:"#475a7c",metalness:.6,roughness:.35}}),'
    'M("coneGeometry",[.1,.3,10],[-.15,-.32,0],{p:{color:"#ffae3d",emissive:"#f59a1b",emissiveIntensity:1.2}},{rotation:[Math.PI,0,0]}),'
    'M("coneGeometry",[.1,.3,10],[.15,-.32,0],{p:{color:"#ffae3d",emissive:"#f59a1b",emissiveIntensity:1.2}},{rotation:[Math.PI,0,0]})]}),'
    'J("mesh",{ref:r,position:[0,.95,.45],visible:!1,children:[J("boxGeometry",{args:[.5,.25,.42]}),'
    'J("meshStandardMaterial",{color:"#e8955a",roughness:.85})]})'
    '].filter(Boolean)})})()})}'
)
REFLEKSI_BUILDER_SIMPLE = [
    ("0:new Q(0,0,4),1:new Q(3,0,0)", "0:new Q(2.8,0,4.6),1:new Q(3,0,0)"),
    ("4.5:new Q(0,0,4),5:new Q(0,0,-12)", "4.5:new Q(2.8,0,4.6),5:new Q(0,0,-12)"),
    # Saat diam menghadap siswa (bukan membelakangi), saat membangun menghadap gerbang
    ("let R=Math.PI;o>=1&&o<4.5&&(R=Math.PI+Math.sin(y)*.1)",
     "let R=-.35;o>=1&&o<4.5&&(R=Math.PI+Math.sin(y)*.1),o>=5&&(R=Math.PI)"),
    # Pekerja tetap di tanah (tanpa jetpack melayang) & tidak menghilang di akhir
    ("3:new Q(1,3.8,0),4:new Q(3,3.8,0)", "3:new Q(1,0,0),4:new Q(3,0,0)"),
    ("5:new Q(0,0,-12)", "5:new Q(2.8,0,4.6)"),
    ("d=o===3||o===4,h=o>=5", "d=!1,h=o>=5"),
    ("o>=5&&(R=Math.PI)", "o>=5&&(R=-.35)"),
]


def patch_refleksi_builder() -> None:
    for path in glob.glob(os.path.join(PUBLIC, "refleksi", "assets", "index-D*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        changed = False
        for old, new in REFLEKSI_BUILDER_SIMPLE:
            if old in js:
                js = js.replace(old, new)
                changed = True
        fn = js.find("function TJ({progress:o})")
        start = js.find('q.jsxDEV("group",{ref:e,position:[0,0,4],children:[', fn)
        end = js.find("function AJ(", fn)
        if fn >= 0 and 0 <= start < end:
            js = js[:start] + REFLEKSI_BUILDER_JSX + js[end:]
            changed = True
            print("[3d]   refleksi: karakter pekerja diperbarui")
        elif 'capsuleGeometry",[.25,.32' in js or '/*ar-worker-jsx*/' in js:
            print("[3d]   refleksi: karakter pekerja sudah diperbarui")
        else:
            print("[3d]   refleksi: PERINGATAN fungsi karakter tidak ditemukan", file=sys.stderr)
        if changed:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(js)

# --- Suasana desa di modul Refleksi ---
# Lingkungan "zona konstruksi" (crane, peti, tiang energi, drone) diganti
# suasana desa: rumput, halaman tanah, jalan setapak, menara gerbang,
# tembok batu lebar berbenteng, rumah desa, pepohonan & semak. Soal tidak berubah.
REFLEKSI_VILLAGE_FN = (
    'function OJ({isARActive:u}={}){/*ar-village*/'
    'const J=(t,p,k)=>q.jsxDEV(t,p,k,!0),'
    'M=(g,a,pos,mat,x)=>J("mesh",Object.assign({position:pos,children:[J(g,{args:a}),J("meshStandardMaterial",mat)]},x||{})),'
    'F=(c,r)=>({color:c,roughness:r==null?.9:r,transparent:!!u,opacity:u?.15:1}),'
    'kids=[];'
    # tanah: rumput, halaman, jalan setapak
    # tanah alami: rumput lembut, halaman tanah bundar dengan peralihan halus, jalan setapak
    'kids.push(M("circleGeometry",[140,64],[0,-.009,0],F("#6c9a46",1),{rotation:[-Math.PI/2,0,0]}));'
    'kids.push(M("circleGeometry",[15.5,64],[0,-.008,-.5],F("#7f9a4e",1),{rotation:[-Math.PI/2,0,0]}));'
    'kids.push(M("circleGeometry",[13.6,64],[0,-.007,-.5],F("#94905a",1),{rotation:[-Math.PI/2,0,0]}));'
    'kids.push(M("circleGeometry",[12.2,64],[0,-.006,-.5],F("#a7875c",1),{rotation:[-Math.PI/2,0,0]}));'
    # (jalan setapak 3,4x16 dihapus: tekstur rumput tertarik memanjang di bidang sempit)
    # rumpun rumput, bunga & batu kecil yang tersebar (deterministik)
    # batu kecil tersebar (lantai rumput dipasang ar-polyfill.js)
    'for(let i=0;i<20;i++){const a=i*2.399,r=12.8+(i*37%23)*.42,gx=Math.cos(a)*r,gz=Math.sin(a)*r;if(Math.abs(gx)<2.6&&gz>11)continue;'
    'i%4===0&&kids.push(M("dodecahedronGeometry",[.28,0],[gx-.9,.12,gz+.5],{color:"#8f8b82",roughness:.95},{rotation:[i,i*2,0]}))}'
    # semak "Blossom Bush" di sepanjang jalan setapak
    '[[-4.6,7.4],[4.9,8.2],[-6.2,12.6],[6.4,13.4],[-3.4,15.8],[3.8,16.6],[-7.6,9.6],[7.9,10.4]].forEach((c,i)=>{'
    'kids.push(J(__ArGlbR,{url:"../rotasi/Bush.glb",position:[c[0],0,c[1]],scale:.6+(i%3)*.08,rot:i*1.3},"bu"+i))});'
    # tembok batu berbenteng (mengapit gerbang, lalu mengelilingi desa);
    # segmen ~3,2 (tekstur batu tidak tertarik memanjang), saling bertumpuk 13%
    # (skala seg/1,6), tembok diperpanjang 0,3 di tiap ujung agar sudut rapat
    'const CAP="#958c7b";'
    'const wall=(x1,z1,x2,z2,h,hi)=>{const dx=x2-x1,dz=z2-z1,L=Math.hypot(dx,dz)+.6,ry=-Math.atan2(dz,dx),n=Math.max(1,Math.round(L/3.4)),seg=L/n,g=[];'
    'for(let i=0;i<n;i++){const t=-L/2+seg*(i+.5);g.push(J(__ArGlbR,{url:hi?"./Wall.glb":"./WallLow.glb",position:[t,0,0],scale:[seg/1.6,h/1.534,1.15],rot:0},"w"+i))}'
    'kids.push(J("group",{position:[(x1+x2)/2,0,(z1+z2)/2],rotation:[0,ry,0],children:g},"wall"+x1+"_"+z1+"_"+x2))};'
    'wall(-11,0,-5.8,0,2.4,0);wall(5.8,0,11,0,2.4,0);'
    'wall(-11,0,-11,-11,2.4);wall(11,0,11,-11,2.4);wall(-11,-11,11,-11,2.4);'
    # menara gerbang (simetris)
    'const tower=(x)=>{kids.push(M("boxGeometry",[1.6,3.6,1.6],[x,1.8,0],{color:"#a89f8c",roughness:.95}));'
    'kids.push(M("boxGeometry",[1.9,.28,1.9],[x,3.74,0],{color:CAP,roughness:.9}));'
    'kids.push(M("coneGeometry",[1.45,1.2,4],[x,4.48,0],{color:"#a5452f",roughness:.7},{rotation:[0,Math.PI/4,0]}))};'
    ''
    # dua rumah desa simetris di balik tembok
    'const house=(x,z,r)=>{kids.push(J(__ArGlbR,{url:"../rotasi/Cottage.glb",position:[x,0,z],scale:2.9,rot:r},"h"+x))};'
    'house(-6.8,-6.2,.25);house(6.8,-6.2,-.25);house(0,-9.3,0);'
    # pepohonan simetris di luar tembok + sepasang semak di samping gerbang
    'const tree=(x,z,s)=>{kids.push(J(__ArGlbR,{url:"../rotasi/Palm.glb",position:[x,0,z],scale:5.2*s,rot:x*.7+z},"t"+x+"_"+z))};'
    '[[12.6,3.4,1],[12.4,-1.6,1.1],[13.4,-6.5,1.05],[13.8,-12.6,.95],[8.6,-14.4,1.1],[3.2,-14.8,.9],[15.6,1.4,1],[11.6,6.8,.9]].forEach(t=>{tree(t[0],t[1],t[2]);tree(-t[0],t[1],t[2])});'
    # semak tambahan di luar tembok (lingkungan tidak gundul)
    '[[12.6,-2.4],[12.9,-9.4],[11.2,-13.2],[5.6,-13.4],[.0,-13.6],[14.8,-4.8],[9.4,4.2],[14.2,4.6]].forEach((b,i)=>{kids.push(J(__ArGlbR,{url:"../rotasi/Bush.glb",position:[b[0],0,b[1]],scale:.62+(i%3)*.1,rot:i*1.7},"ob"+i));b[0]&&kids.push(J(__ArGlbR,{url:"../rotasi/Bush.glb",position:[-b[0],0,b[1]],scale:.62+(i%3)*.1,rot:-i*1.7},"oc"+i))});'
    '[[6.4,.95]].forEach(b=>{kids.push(J(__ArGlbR,{url:"../rotasi/Bush.glb",position:[b[0],0,b[1]],scale:.62,rot:.4},"gb1"));kids.push(J(__ArGlbR,{url:"../rotasi/Bush.glb",position:[-b[0],0,b[1]],scale:.62,rot:-.4},"gb2"))});'
    'return J("group",{children:kids})}'
)


def patch_refleksi_village() -> None:
    for path in glob.glob(os.path.join(PUBLIC, "refleksi", "assets", "index-D*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        start = js.find("function OJ({isARActive:u}={})")
        end = js.find("function ", start + 20)
        if start < 0 or end < 0:
            print("[3d]   refleksi: PERINGATAN fungsi lantai tidak ditemukan", file=sys.stderr)
            continue
        if js[start:end] == REFLEKSI_VILLAGE_FN:
            print("[3d]   refleksi: suasana desa sudah terpasang")
            continue
        if "function __ArGlbR(" not in js:
            js = js[:start] + REFLEKSI_GLB_COMP + js[start:]
            start = js.find("function OJ({isARActive:u}={})"); end = js.find("function ", start + 20)
        js = js[:start] + REFLEKSI_VILLAGE_FN + js[end:]
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(js)
        print("[3d]   refleksi: suasana desa dipasang")

# --- Rotasi: monyet diganti model 3D animasi (rotasi/Monkey.glb) ---
# Model maskot monyet (Meshy AI, animasi "Running" Mixamo) dimuat dengan
# GLTFLoader bawaan bundel (W7) & AnimationMixer (Lk). Animasi lari diputar
# saat monyet bergerak (rotasi berlangsung) dan berhenti saat diam.
ROTASI_MONKEY_FN = (
    'function Yj({isMoving:c}){/*ar-monkey-glb*/'
    'const g=ke.useRef(null),st=ke.useRef({});'
    'ke.useEffect(()=>{let dead=!1,root=null;'
    'new W7().load("./Monkey.glb",gl=>{if(dead||!g.current)return;root=gl.scene;'
    'root.traverse(o=>{if(o.isMesh){o.castShadow=!0;o.frustumCulled=!1}});'
    'g.current.add(root);const mx=new Lk(root),clip=gl.animations&&gl.animations[0],act=clip?mx.clipAction(clip):null;'
    'act&&(act.play(),act.paused=!0);st.current={mx:mx,act:act}},void 0,e=>console.warn("Monkey.glb gagal dimuat",e));'
    'return()=>{dead=!0;try{st.current.mx&&st.current.mx.stopAllAction();root&&g.current&&g.current.remove(root)}catch(e){}}},[]);'
    'Xh((o,dt)=>{const s=st.current;if(!s.mx)return;if(s.act)s.act.paused=!c;s.mx.update(Math.min(dt||0,.05))});'
    'return te.jsxDEV("group",{ref:g,scale:.13,position:[0,0,0]},void 0,!1,void 0,this)}'
)


def patch_rotasi_monkey() -> None:
    for path in glob.glob(os.path.join(PUBLIC, "rotasi", "assets", "index-*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        start = js.find("function Yj({isMoving:c})")
        end = js.find("function ", start + 20)
        if start < 0 or end < 0:
            print("[3d]   rotasi: PERINGATAN komponen monyet tidak ditemukan", file=sys.stderr)
            continue
        if js[start:end] == ROTASI_MONKEY_FN:
            print("[3d]   rotasi: model monyet GLB sudah terpasang")
            continue
        js = js[:start] + ROTASI_MONKEY_FN + js[end:]
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(js)
        print("[3d]   rotasi: model monyet GLB dipasang")
    if not os.path.exists(os.path.join(PUBLIC, "rotasi", "Monkey.glb")):
        print("[3d]   rotasi: PERINGATAN rotasi/Monkey.glb tidak ada", file=sys.stderr)

# --- Rotasi: serigala (predator) diganti model 3D ber-rig (rotasi/Wolf.glb) ---
# Model Meshy aslinya tidak punya rig; kerangka 20 tulang + bobot kulit +
# animasi "Running" dibuat oleh tools/wolf-rig/. Animasi diputar saat mengejar.
ROTASI_WOLF_FN = (
    'function Zj({isMoving:c}){/*ar-wolf-glb*/'
    'const g=ke.useRef(null),st=ke.useRef({});'
    'ke.useEffect(()=>{let dead=!1,root=null;'
    'new W7().load("./Wolf.glb",gl=>{if(dead||!g.current)return;root=gl.scene;'
    'root.traverse(o=>{if(o.isMesh){o.castShadow=!0;o.frustumCulled=!1}});'
    'g.current.add(root);const mx=new Lk(root),clip=gl.animations&&gl.animations[0],act=clip?mx.clipAction(clip):null;'
    'act&&(act.play(),act.paused=!0);st.current={mx:mx,act:act}},void 0,e=>console.warn("Wolf.glb gagal dimuat",e));'
    'return()=>{dead=!0;try{st.current.mx&&st.current.mx.stopAllAction();root&&g.current&&g.current.remove(root)}catch(e){}}},[]);'
    'Xh((o,dt)=>{const s=st.current;if(!s.mx)return;if(s.act)s.act.paused=!c;s.mx.update(Math.min(dt||0,.05))});'
    'return te.jsxDEV("group",{ref:g,scale:.13,position:[0,0,0]},void 0,!1,void 0,this)}'
)


def patch_rotasi_wolf() -> None:
    for path in glob.glob(os.path.join(PUBLIC, "rotasi", "assets", "index-*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        start = js.find("function Zj({isMoving:c})")
        end = js.find("function ", start + 20)
        if start < 0 or end < 0:
            print("[3d]   rotasi: PERINGATAN komponen predator tidak ditemukan", file=sys.stderr)
            continue
        if js[start:end] == ROTASI_WOLF_FN:
            print("[3d]   rotasi: model serigala GLB sudah terpasang")
            continue
        js = js[:start] + ROTASI_WOLF_FN + js[end:]
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(js)
        print("[3d]   rotasi: model serigala GLB dipasang")

# --- Rotasi: lingkungan hutan alami di sekitar papan ---
ROTASI_FOREST_FN = (
    'function __arForestEls(c){/*ar-forest*/'
    'const J=(t,p,k)=>te.jsxDEV(t,p,k,!0),'
    'M=(g,a,pos,mat,x)=>J("mesh",Object.assign({position:pos,children:[J(g,{args:a}),J("meshStandardMaterial",mat)]},x||{})),'
    'out=[],cam=!!window.__arCameraActive;'
    # lantai hutan (tidak ditampilkan saat kamera AR agar lantai asli terlihat)
    'cam||out.push(M("circleGeometry",[90*c,64],[0,-.036,0],{color:"#7d5d3d",roughness:1},{rotation:[-Math.PI/2,0,0]}));'
    'cam||out.push(M("circleGeometry",[6.4*c,48],[0,-.034,0],{color:"#7d5d3d",roughness:1},{rotation:[-Math.PI/2,0,0]}));'
    # cincin pepohonan memakai komponen pohon bawaan modul (qj)
    'const N=12;for(let i=0;i<N;i++){const a=i/N*Math.PI*2+(i%3)*.07,r=(i%2?8.6:7.7)*c+(i%5)*.12*c;'
    # sisi depan (menghadap kamera, z+) dibiarkan terbuka agar kisi tidak tertutup
    'if(Math.sin(a)>.4)continue;'
    'out.push(J(qj,{position:[Math.cos(a)*r,0,Math.sin(a)*r],type:i%3===1?"oak":"pine"},"f"+i))}'
    'for(let i=0;i<16;i++){const a=i/16*Math.PI*2+.19,r=(11+(i%3)*.9)*c;if(Math.sin(a)>.62)continue;'
    'out.push(J(qj,{position:[Math.cos(a)*r,0,Math.sin(a)*r],type:i%2?"oak":"pine"},"g"+i))}'
    # batu, semak, kayu tumbang
    'const R=[[6.0,.4,.32],[-6.2,1.6,.26],[2.4,-6.1,.3],[-3.1,6.0,.24],[5.6,-3.6,.22],[-5.4,-4.2,.3]];'
    'R.forEach((b,i)=>out.push(M("dodecahedronGeometry",[b[2]*c,0],[b[0]*c,b[2]*c*.55,b[1]*c],{color:i%2?"#8d8f8a":"#7b7d78",roughness:.95},{rotation:[i,i*2,0]})));'
    'const S=[[5.9,2.4],[-5.9,-1.9],[-1.6,-6.2],[6.1,-1.2],[-6.0,3.4],[3.6,-6.3],[-4.4,-5.8],[6.7,4.6],[-6.8,5.2],[1.2,-7.4],[-7.6,.6],[7.7,-.4],[4.2,7.2],[-3.9,7.6],[.4,8.1]];'
    'S.forEach((b,i)=>out.push(J(__ArRotGlb,{url:"./Bush.glb",position:[b[0]*c,0,b[1]*c],scale:(.58+(i%3)*.08)*c,rot:i*1.9},"bu"+i)));'
    'out.push(M("cylinderGeometry",[.12*c,.14*c,1.6*c,8],[5.9*c,.12*c,6.2*c],{color:"#7a5230",roughness:.9},{rotation:[0,.6,Math.PI/2]}));'
    'out.push(M("cylinderGeometry",[.1*c,.12*c,1.3*c,8],[-6.3*c,.1*c,-5.8*c],{color:"#6b4728",roughness:.9},{rotation:[0,-.9,Math.PI/2]}));'
    'return out}'
    'function __ArRotGlb({url:u,position:p,scale:s,rot:r}){'
    'const g=ke.useRef(null);'
    'ke.useEffect(()=>{let dead=!1,inst=null;window.__arRotC=window.__arRotC||{};'
    'const P=window.__arRotC[u]||(window.__arRotC[u]=new Promise((res,rej)=>new W7().load(u,x=>res(x.scene),void 0,rej)));'
    'P.then(sc=>{if(dead||!g.current)return;inst=sc.clone(!0);inst.traverse(o=>{o.isMesh&&(o.castShadow=!0,o.receiveShadow=!0)});g.current.add(inst)}).catch(err=>console.warn(u+" gagal dimuat",err));'
    'return()=>{dead=!0;try{inst&&g.current&&g.current.remove(inst)}catch(err){}}},[u]);'
    'Xh(()=>{g.current&&window.__arGroundH&&(g.current.position.y=window.__arGroundH(p[0],p[2],"rotasi"))});'
    'return te.jsxDEV("group",{ref:g,position:p,scale:s,rotation:[0,r||0,0]},void 0,!1,void 0,this)}'
)


def patch_rotasi_forest() -> None:
    for path in glob.glob(os.path.join(PUBLIC, "rotasi", "assets", "index-*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        changed = False
        # sisipkan / perbarui fungsi lingkungan hutan sebelum komponen papan (Jj)
        if "function __arForestEls(c)" in js:
            st = js.find("function __arForestEls(c)"); en = js.find("function Jj(", st)
            if js[st:en] != ROTASI_FOREST_FN:
                js = js[:st] + ROTASI_FOREST_FN + js[en:]; changed = True
        else:
            st = js.find("function Jj({scale:c})")
            if st < 0:
                print("[3d]   rotasi: PERINGATAN papan tidak ditemukan", file=sys.stderr); continue
            js = js[:st] + ROTASI_FOREST_FN + js[st:]; changed = True
        old = 'function Jj({scale:c}){return te.jsxDEV("group",{children:['
        new = 'function Jj({scale:c}){return te.jsxDEV("group",{children:[...__arForestEls(c),'
        if new not in js and old in js:
            js = js.replace(old, new); changed = True
        reps = [
            ('Math.floor(Math.random()*8)+12', 'Math.floor(Math.random()*3)+5'),   # 5-7 pohon di papan (ringan di HP)
            ('color:"#4A2E12",roughness:.7', 'color:"#7d5d3d",roughness:1'),      # tepi papan menyatu dgn tanah
            ('color:"#7a5a3a",roughness:.95', 'color:"#7d5d3d",roughness:1'),
            ('color:"#22541d",roughness:.6', 'color:"#7d5d3d",roughness:1'),      # tanah papan = tanah bundar
            ('color:"#5c9a3a",roughness:.95', 'color:"#7d5d3d",roughness:1'),
            ('color:"#9a7650",roughness:.95', 'color:"#7d5d3d",roughness:1'),
            ('[[-5.2*c,-5.2*c],[5.2*c,-5.2*c],[-5.2*c,5.2*c],[5.2*c,5.2*c]].map(', '[].map('),  # tiang & bola emas dihapus
            ('opacity:.18,depthWrite:!1', 'opacity:.05,depthWrite:!1'),            # warna kuadran lembut, menyatu dgn tanah
            ('opacity:.09,depthWrite:!1', 'opacity:.05,depthWrite:!1'),
            # menyatu seperti Dilatasi: kisi cokelat tua samar (bukan putih),
            # alas papan setipis kertas sehingga tepinya tidak terlihat
            ('sectionColor:"#ffffff",cellColor:"#e2e8f0",fadeDistance:10', 'sectionColor:"#3f2b19",cellColor:"#3f2b19",cellThickness:1.1,sectionThickness:1.1,fadeDistance:10'),
            ('args:[10.6*c,.03,10.6*c],position:[0,-.02,0]', 'args:[10.6*c,.002,10.6*c],position:[0,-.006,0]'),
            ('opacity:.05,depthWrite:!1', 'opacity:.03,depthWrite:!1'),
            # pohon tidak lagi ditaruh di atas kisi (menumpuk dgn garis, angka & hewan);
            # pepohonan tetap mengelilingi papan
            ('(Z=e.trees)==null?void 0:Z.map(', '(Z=e.trees)==null?void 0:Z.filter(()=>!1).map('),
        ]
        for a, b in reps:
            if a in js:
                js = js.replace(a, b); changed = True
        if changed:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(js)
            print("[3d]   rotasi: lingkungan hutan dipasang/diperbarui")
        else:
            print("[3d]   rotasi: lingkungan hutan sudah terpasang")

# --- Rotasi: rumah Zona Aman diganti model "Cozy Clay Cottage" (rotasi/Cottage.glb) ---
# Mesh asli 1,08 juta segitiga (39 MB) disederhanakan ke 26 ribu segitiga
# dengan menjaga jahitan UV (tools/mesh-optimizer/decimate_tex.py): 1,5 MB.
ROTASI_COTTAGE_FN = (
    'function __ArCottage(){/*ar-cottage-glb*/'
    'const g=ke.useRef(null);'
    'ke.useEffect(()=>{let dead=!1,root=null;'
    'new W7().load("./Cottage.glb",gl=>{if(dead||!g.current)return;root=gl.scene;'
    'root.traverse(o=>{if(o.isMesh){o.castShadow=!0}});g.current.add(root)},void 0,e=>console.warn("Cottage.glb gagal dimuat",e));'
    'return()=>{dead=!0;try{root&&g.current&&g.current.remove(root)}catch(e){}}},[]);'
    'return te.jsxDEV("group",{ref:g,scale:.3,rotation:[0,-Math.PI/2,0]},void 0,!1,void 0,this)}'
)


def patch_rotasi_cottage() -> None:
    for path in glob.glob(os.path.join(PUBLIC, "rotasi", "assets", "index-*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        changed = False
        if "function __ArCottage()" not in js:
            st = js.find("function Jj(") if "function __arForestEls(c)" not in js else js.find("function __arForestEls(c)")
            js = js[:st] + ROTASI_COTTAGE_FN + js[st:]; changed = True
        elif ROTASI_COTTAGE_FN not in js:
            # versi lama (mis. skala berbeda) -> ganti dengan versi terbaru
            st = js.find("function __ArCottage()")
            tail = ',void 0,!1,void 0,this)}'
            en = js.find(tail, st) + len(tail)
            js = js[:st] + ROTASI_COTTAGE_FN + js[en:]; changed = True
        start = js.find('te.jsxDEV("group",{scale:.4,children:[te.jsxDEV(bs,{args:[.5,.4,.5]')
        if start >= 0:
            end = js.find(',te.jsxDEV(sl,{position:[0,.35,0],fontSize:.04,color:"#0d9488"', start)
            if end > start:
                js = js[:start] + 'te.jsxDEV(__ArCottage,{},void 0,!1,void 0,this)' + js[end:]; changed = True
        if changed:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(js)
            print("[3d]   rotasi: rumah cottage GLB dipasang")
        else:
            print("[3d]   rotasi: rumah cottage GLB sudah terpasang")

# --- Rotasi: semua pohon diganti model "Tropical Palm Tree" (rotasi/Palm.glb) ---
# Model dimuat SEKALI (cache bersama), tiap pohon memakai klon ringan dengan
# rotasi & skala bervariasi agar alami. Kualitas asli dipertahankan.
ROTASI_PALM_FN = (
    'function qj({position:c,type:e="pine"}){/*ar-palm-glb*/'
    'const g=ke.useRef(null);'
    'ke.useEffect(()=>{let dead=!1,inst=null;'
    'const P=window.__arPalmP||(window.__arPalmP=new Promise((res,rej)=>new W7().load("./Palm.glb",gl=>{gl.scene.traverse(o=>{o.isMesh&&(o.castShadow=!0)});res(gl.scene)},void 0,rej)));'
    'P.then(sc=>{if(dead||!g.current)return;inst=sc.clone(!0);g.current.add(inst)}).catch(err=>console.warn("Palm.glb gagal dimuat",err));'
    'return()=>{dead=!0;try{inst&&g.current&&g.current.remove(inst)}catch(err){}}},[]);'
    'const h=Math.abs(Math.sin((c[0]+1)*12.9898+(c[2]+1)*78.233))*1e4%1,'
    's=(e==="oak"?.31:e==="bush"?.21:.27)*(.85+h*.35)*(Math.max(Math.abs(c[0]),Math.abs(c[2]))>1.1?1.9:1.3);'
    'Xh(()=>{g.current&&window.__arGroundH&&(g.current.position.y=window.__arGroundH(c[0],c[2],"rotasi"))});'   # berdiri di permukaan bukit
    'return te.jsxDEV("group",{ref:g,position:c,rotation:[0,h*Math.PI*2,0],scale:s},void 0,!1,void 0,this)}'
)


def patch_rotasi_palm() -> None:
    for path in glob.glob(os.path.join(PUBLIC, "rotasi", "assets", "index-*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        start = js.find('function qj({position:c,type:e="pine"})')
        end = js.find("function ", start + 20)
        if start < 0 or end < 0:
            print("[3d]   rotasi: PERINGATAN komponen pohon tidak ditemukan", file=sys.stderr); continue
        if js[start:end] == ROTASI_PALM_FN:
            print("[3d]   rotasi: pohon palem GLB sudah terpasang"); continue
        js = js[:start] + ROTASI_PALM_FN + js[end:]
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(js)
        print("[3d]   rotasi: pohon palem GLB dipasang")

# --- Dilatasi: gajah kotak diganti model "Gentle Giant" (dilatasi/Elephant.glb) ---
# 246 ribu -> 30 ribu segitiga (jahitan UV terjaga), 1 MB. Model diskalakan
# agar keempat kakinya tepat berada di titik A, B, C, D (offset +-1 dari pusat),
# sehingga perhitungan dilatasi tetap benar. Mendukung opasitas (gajah bayangan)
# dan warna sorot saat jawaban benar.
DILATASI_ELEPHANT_FN = (
    'function vL({scaleFactor:c,targetPosition:e=[0,0,0],initialPosition:t,opacity:r=1,skinColor:a="#7A8B99",earColor:o="#697885"}){/*ar-elephant-glb-anim*/'
    'const d=qe.useRef(null),inner=qe.useRef(null),mats=qe.useRef([]),anim=qe.useRef(null);'
    'qe.useEffect(()=>{d.current&&t&&d.current.position.set(...t)},[t]);'
    'qe.useEffect(()=>{let dead=!1,inst=null;'
    'const P=window.__arElephP||(window.__arElephP=__arDilLoad("./Elephant.glb"));'
    'P.then(gl=>{if(dead||!inner.current)return;inst=__arSkClone(gl.scene);const ms=[];'
    'inst.traverse(m=>{if(m.isMesh){m.material=m.material.clone();m.castShadow=!0;m.frustumCulled=!1;ms.push(m.material)}});'
    'mats.current=ms;inner.current.add(inst);'
    # animasi Idle: belalai berayun/melengkung, kepala mengangguk, telinga mengipas
    'const clip=gl.animations&&gl.animations[0];if(clip){const mx=new lG(inst),act=mx.clipAction(clip);act.play();mx.__d=clip.duration;anim.current=mx}'
    'apply()}).catch(err=>console.warn("Elephant.glb gagal dimuat",err));'
    'return()=>{dead=!0;try{anim.current&&anim.current.stopAllAction();inst&&inner.current&&inner.current.remove(inst)}catch(err){}}},[]);'
    'const apply=()=>{const hi=a!=="#7A8B99";mats.current.forEach(m=>{m.transparent=r<1;m.opacity=r;m.depthWrite=r>=1;'
    'if(m.color){m.color.set("#ffffff");if(hi){const t=m.color.clone().set(a);m.color.lerp(t,.38)}}m.needsUpdate=!0})};'
    'qe.useEffect(apply,[r,a]);'
    'ud((st0,dt)=>{anim.current&&anim.current.setTime(st0.clock.elapsedTime%anim.current.__d);d.current&&(mL.set(c,c,c),d.current.scale.lerp(mL,.1),gL.set(e[0],e[1],e[2]),d.current.position.lerp(gL,.1))});'
    'return O.jsxDEV("group",{ref:d,children:O.jsxDEV("group",{ref:inner,scale:[4.6,3.9,3.2],position:[0,0,.727]},void 0,!1,void 0,this)},void 0,!1,void 0,this)}'
)

# --- Dilatasi: hutan diganti model 3D: rusa -> monyet, dinosaurus -> serigala,
# pohon kerucut/bulat -> palem. Model ber-rig dikloning dengan kerangka sendiri
# (__arSkClone) & dimuat sekali (cache). Hewan berkeliling pelan sambil
# memutar animasi larinya (monyet: jalan santai bergantian berdiri diam).
DILATASI_HELPERS = (
    'function __arDilLoad(u){/*ar-dil-helpers*/window.__arDilC=window.__arDilC||{};'
    'return window.__arDilC[u]||(window.__arDilC[u]=new Promise((res,rej)=>new Q3().load(u,res,void 0,rej)))}'
    'function __arSkClone(src){const c=src.clone(!0),bones={};c.traverse(o=>{o.isBone&&(bones[o.name]=o)});'
    'c.traverse(o=>{if(o.isSkinnedMesh){const sk=o.skeleton;o.bind(new sk.constructor(sk.bones.map(b=>bones[b.name]||b),sk.boneInverses),o.bindMatrix)}});return c}'
    'function __arDilAnimal({position:c,scale:e=1,rotation:t=0,url:u,k:k,R:R0,sp:sp,walk:wk}){'
    'const g=qe.useRef(null),inner=qe.useRef(null),st=qe.useRef({});'
    'qe.useEffect(()=>{let dead=!1,inst=null;'
    '__arDilLoad(u).then(gl=>{if(dead||!inner.current)return;inst=__arSkClone(gl.scene);'
    'inst.traverse(o=>{if(o.isMesh){o.castShadow=!0;o.frustumCulled=!1}});inner.current.add(inst);'
    'const clip=gl.animations&&gl.animations[0];if(clip){const mx=new lG(inst),act=mx.clipAction(clip);act.timeScale=wk?.32:.7;act.time=Math.random()*clip.duration;act.play();st.current.mx=mx;st.current.act=act}})'
    '.catch(err=>console.warn(u+" gagal dimuat",err));'
    'return()=>{dead=!0;try{st.current.mx&&st.current.mx.stopAllAction();inst&&inner.current&&inner.current.remove(inst)}catch(err){}}},[]);'
    'ud((f,dt)=>{const s=st.current,d=Math.min(dt||0,.05);'
    # jalan santai: 60% waktu berjalan pelan, 40% berdiri diam (animasi berhenti)
    'const mv=!wk||((f.clock.getElapsedTime()*.09+Math.abs(t))%1)<.6;s.act&&(s.act.paused=!mv);'
    's.mx&&s.mx.update(d);if(!g.current)return;s.th=(s.th==null?t:s.th)+(mv?d*sp:0);'
    'const th=s.th,x=c[0]+Math.cos(th)*R0*e,z=c[2]+Math.sin(th)*R0*e;'
    'g.current.position.set(x,A4(x,z),z);g.current.rotation.y=sp>0?-th:Math.PI-th});'
    'return O.jsxDEV("group",{ref:g,name:"arDeco",position:c,scale:[e,e,e],visible:c[2]<=8,children:O.jsxDEV("group",{ref:inner,scale:k},void 0,!1,void 0,this)},void 0,!1,void 0,this)}'
    # model statis (semak/rumput); rumput disembunyikan saat kamera AR
    'function __arDilModel({url:u,position:c,scale:e=1,ro:ro=0,grass:gr}){'
    'const g=qe.useRef(null);'
    'qe.useEffect(()=>{let dead=!1,inst=null;'
    '__arDilLoad(u).then(gl=>{if(dead||!g.current)return;inst=gl.scene.clone(!0);inst.traverse(o=>{o.isMesh&&(o.castShadow=!1,o.receiveShadow=!0)});g.current.add(inst)})'
    '.catch(err=>console.warn(u+" gagal dimuat",err));'
    'return()=>{dead=!0;try{inst&&g.current&&g.current.remove(inst)}catch(err){}}},[u]);'
    'ud(()=>{gr&&g.current&&(g.current.visible=!window.__arCameraActive&&!window.location.search.includes("marker=1"))});'
    'return O.jsxDEV("group",{ref:g,position:c,rotation:[0,ro,0],scale:e},void 0,!1,void 0,this)}'
    'function __arDilPalm({position:c,scale:e=1}){'
    'const g=qe.useRef(null);'
    'qe.useEffect(()=>{let dead=!1,inst=null;'
    '__arDilLoad("../rotasi/Palm.glb").then(gl=>{if(dead||!g.current)return;inst=gl.scene.clone(!0);inst.traverse(o=>{o.isMesh&&(o.castShadow=!0)});g.current.add(inst)})'
    '.catch(err=>console.warn("Palm.glb gagal dimuat",err));'
    'return()=>{dead=!0;try{inst&&g.current&&g.current.remove(inst)}catch(err){}}},[]);'
    'const h=Math.abs(Math.sin((c[0]+1)*12.9898+(c[2]+1)*78.233))*1e4%1;'
    'return O.jsxDEV("group",{ref:g,name:"arDeco",position:c,rotation:[0,h*Math.PI*2,0],scale:4.6*e*(.85+h*.3),visible:c[2]<=8},void 0,!1,void 0,this)}'
)
DILATASI_FOREST = [
    # nama komponen, tanda tangan, isi baru
    ("BX", "function BX({position:c,scale:e=1})",
     'function BX({position:c,scale:e=1}){/*ar-dil-palm*/return O.jsxDEV(__arDilPalm,{position:c,scale:e},void 0,!1,void 0,this)}'),
    ("UX", "function UX({position:c,scale:e=1})",
     'function UX({position:c,scale:e=1}){/*ar-dil-palm*/return O.jsxDEV(__arDilPalm,{position:c,scale:e*1.1},void 0,!1,void 0,this)}'),
    ("PX", "function PX({position:c,scale:e=1,rotation:t=0})",
     'function PX({position:c,scale:e=1,rotation:t=0}){/*ar-dil-monkey*/return O.jsxDEV(__arDilAnimal,'
     '{position:c,scale:e,rotation:t,url:"../rotasi/Monkey.glb",k:.85,R:1.4,sp:.12,walk:!0},void 0,!1,void 0,this)}'),
    # semak bundar -> semak "Blossom Bush"
    ("OX", "function OX({position:c,scale:e=1})",
     'function OX({position:c,scale:e=1}){/*ar-dil-bush*/const h=Math.abs(Math.sin((c[0]+e)*12.9898+e*78.233))*1e4%1;'
     'return O.jsxDEV(__arDilModel,{url:"../rotasi/Bush.glb",position:[c[0],c[1]-e*.3,c[2]],scale:e*.8,ro:h*6.283},void 0,!1,void 0,this)}'),
    ("FX", "function FX({position:c,scale:e=1,rotation:t=0})",
     'function FX({position:c,scale:e=1,rotation:t=0}){/*ar-dil-wolf*/return O.jsxDEV(__arDilAnimal,'
     '{position:c,scale:e,rotation:t,url:"../rotasi/Wolf.glb",k:.8,R:2.2,sp:-.3},void 0,!1,void 0,this)}'),
]


DILATASI_DECO_WRAP = [
    ('O.jsxDEV(OX,{position:[f.x,f.y+f.s*.3,f.z],scale:f.s}',
     'O.jsxDEV("group",{name:"arDeco",position:[f.x,f.y+f.s*.3,f.z],children:O.jsxDEV(OX,{position:[0,0,0],scale:f.s})}'),
    ('O.jsxDEV(LX,{position:[f.x,f.y,f.z],scale:f.s}',
     'O.jsxDEV("group",{name:"arDeco",position:[f.x,f.y,f.z],children:O.jsxDEV(LX,{position:[0,0,0],scale:f.s})}'),
    ('O.jsxDEV(kX,{position:[f.x,f.y,f.z],scale:1,rotation:f.r}',
     'O.jsxDEV("group",{name:"arDeco",position:[f.x,f.y,f.z],children:O.jsxDEV(kX,{position:[0,0,0],scale:1,rotation:f.r})}'),
]


def patch_dilatasi_forest() -> None:
    for path in glob.glob(os.path.join(PUBLIC, "dilatasi", "assets", "index-*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        changed = []
        # fungsi bantu disisipkan / diperbarui tepat sebelum komponen rusa (PX)
        px = js.find("function PX(")
        if px < 0:
            print("[3d]   dilatasi: PERINGATAN komponen hutan tidak ditemukan", file=sys.stderr); continue
        st = js.find("function __arDilLoad(")
        if st < 0:
            js = js[:px] + DILATASI_HELPERS + js[px:]; changed.append("helper")
        elif js[st:px] != DILATASI_HELPERS:
            js = js[:st] + DILATASI_HELPERS + js[px:]; changed.append("helper")
        for name, sig, new in DILATASI_FOREST:
            a = js.find(sig)
            b = js.find("function ", a + 20)
            if a < 0 or b < 0:
                print(f"[3d]   dilatasi: PERINGATAN {name} tidak ditemukan", file=sys.stderr); continue
            if js[a:b] != new:
                js = js[:a] + new + js[b:]; changed.append(name)
        # semak, kolam & menara pengawas juga dekorasi (arDeco): tidak ikut
        # menentukan pusat diorama di mode AR, yang jauh disembunyikan
        for o2, n2 in DILATASI_DECO_WRAP:
            if o2 in js:
                js = js.replace(o2, n2); changed.append("dekorasi")
        # menara pengawas dihapus
        old = "const P=1;for(let z=0;z<P;z++){const G=N(3);G&&y.push("
        if old in js:
            js = js.replace(old, "const P=0;for(let z=0;z<P;z++){const G=N(3);G&&y.push("); changed.append("menara dihapus")
        # 10 semak (bukan 20) agar ringan
        for old in ("const U=20;for(let z=0;z<U;z++){const G=N(1);G&&h.push(", "const U=16;for(let z=0;z<U;z++){const G=N(1);G&&h.push("):
            if old in js:
                js = js.replace(old, "const U=10;for(let z=0;z<U;z++){const G=N(1);G&&h.push("); changed.append("jumlah semak")
        # serigala (pengganti dinosaurus) cukup 1
        old = "const D=2;for(let z=0;z<D;z++){const G=N(4);G&&b.push("
        if old in js:
            js = js.replace(old, "const D=1;for(let z=0;z<D;z++){const G=N(4,400);G&&b.push("); changed.append("serigala 1")
        # (penempatan acak hanya 50 percobaan; serigala tunggal harus selalu dapat tempat)
        old = "const D=1;for(let z=0;z<D;z++){const G=N(4);G&&b.push("
        if old in js:
            js = js.replace(old, "const D=1;for(let z=0;z<D;z++){const G=N(4,400);G&&b.push("); changed.append("serigala pasti ada")
        # 8 palem (bukan 14 pohon) agar tetap ringan di HP
        for old in ("for(let z=0;z<14;z++){const G=N(3);G&&f.push(", "for(let z=0;z<10;z++){const G=N(3);G&&f.push("):
            if old in js:
                js = js.replace(old, "for(let z=0;z<8;z++){const G=N(3);G&&f.push("); changed.append("jumlah pohon")
        if changed:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(js)
            print("[3d]   dilatasi: hutan (monyet, serigala, palem) dipasang: " + ", ".join(changed))
        else:
            print("[3d]   dilatasi: hutan (monyet, serigala, palem) sudah terpasang")


def patch_dilatasi_elephant() -> None:
    for path in glob.glob(os.path.join(PUBLIC, "dilatasi", "assets", "index-*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        start = js.find('function vL({scaleFactor:c,targetPosition:e=[0,0,0],initialPosition:t,opacity:r=1,skinColor:a="#7A8B99"')
        end = js.find("function ", start + 30)
        if start < 0 or end < 0:
            print("[3d]   dilatasi: PERINGATAN komponen gajah tidak ditemukan", file=sys.stderr); continue
        if js[start:end] == DILATASI_ELEPHANT_FN:
            print("[3d]   dilatasi: model gajah GLB sudah terpasang"); continue
        js = js[:start] + DILATASI_ELEPHANT_FN + js[end:]
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(js)
        print("[3d]   dilatasi: model gajah GLB dipasang")

# --- Translasi: guncangan lembut, rumah cottage, pohon palem tertata ---
TRANSLASI_PATCHES = [
    # Papan TIDAK bergetar (titik koordinat mudah dibaca); hanya goyangan lembut sekitar
    ("this.shakeTime+=.05;let i=.005;this.gameBoard.position.set(this.arPlacedPosition.x+(Math.random()-.5)*i,this.arPlacedPosition.y,this.arPlacedPosition.z+(Math.random()-.5)*i),",
     "this.shakeTime+=.02;this.gameBoard.position.copy(this.arPlacedPosition),"),
    ("r.rotation.z=Math.sin(this.shakeTime+s)*.03,r.rotation.x=Math.cos(this.shakeTime+s)*.03",
     "r.rotation.z=Math.sin(this.shakeTime+s)*.012,r.rotation.x=Math.cos(this.shakeTime+s)*.012"),
    ("r.rotation.z=Math.sin(this.shakeTime+s*2)*.03,r.rotation.x=Math.cos(this.shakeTime+s*2)*.03",
     "r.rotation.z=Math.sin(this.shakeTime+s*2)*.012,r.rotation.x=Math.cos(this.shakeTime+s*2)*.012"),
    ("Math.sin(this.shakeTime*1.5)*.02,", "Math.sin(this.shakeTime*1.5)*.006,"),
    ("Math.cos(this.shakeTime*1.2)*.02)", "Math.cos(this.shakeTime*1.2)*.006)"),
    # 12 pohon palem (bukan 24 pohon acak) -> rapi & ringan
    ("for(let h=0;h<24;h++){let p=this.createTree(h%3)", "for(let h=0;h<12;h++){let p=this.createTree(h%3)"),
    # Penataan melingkar yang teratur (pohon & reruntuhan berselang-seling)
    ("let m=p[y],g=y%2===0?\"x\":\"z\",v=y%4<2?1:-1,b=0,E=0;g===\"x\"?(b=v*(f+Math.random()*(h-f)),E=(Math.random()-.5)*(h*2)):(E=v*(f+Math.random()*(h-f)),b=(Math.random()-.5)*(h*2));",
     "let m=p[y],_t=y<this.trees.length,_j=_t?y:y-this.trees.length,_nn=_t?this.trees.length:this.ruins.length,_a=_t?Math.PI*(.88+1.24*_j/Math.max(1,_nn-1)):Math.PI*(.12+.76*_j/Math.max(1,_nn-1)),_r=_t?h+.014:f+.016,b=Math.cos(_a)*_r,E=Math.sin(_a)*_r;"),
    ("m.position.set(b,D,E),m.rotation.set(0,Math.random()*Math.PI*2,0)}", "m.position.set(b,D,E),m.rotation.set(0,_a*1.7,0)}"),
    # Reruntuhan mengikuti tepi persegi papan (di luar kisi, tidak menumpuk di sudut)
    ("_r=_t?h+.014:f+.016,", "_r=_t?h+.014:(f+.03)/Math.max(Math.abs(Math.cos(_a)),Math.abs(Math.sin(_a))),"),
]
TRANSLASI_GLB_HELPER = (
    'window.__arGlb=window.__arGlb||function(L,url){window.__arGlbC=window.__arGlbC||{};'
    'return window.__arGlbC[url]||(window.__arGlbC[url]=new Promise((res,rej)=>new L().load(url,g=>res(g.scene),void 0,rej)))};'
)
TRANSLASI_PATCHES += [
    ("setPixelRatio(Math.min(window.devicePixelRatio,1.5)", "setPixelRatio(Math.min(window.devicePixelRatio,1.75)"),
    # semak "Blossom Bush" di belakang papan (lantai rumput dipasang ar-polyfill.js)
    ("this.loadModels();for(let h=0;h<12;h++){let p=this.createTree(h%3)",
     "this.loadModels();{/*ar-bush*/let _b=new Yt;this.gameBoard.add(_b);" + TRANSLASI_GLB_HELPER +
     "for(let i=0;i<7;i++){const a=Math.PI*(.95+i*.185),r=.262;window.__arGlb(dm,\"../rotasi/Bush.glb\").then(sc=>{const c=sc.clone(!0);c.scale.setScalar(.034);c.position.set(Math.cos(a)*r,0,Math.sin(a)*r);c.rotation.y=i*1.7;_b.add(c)}).catch(()=>{})}}"
     "for(let h=0;h<12;h++){let p=this.createTree(h%3)"),
    # tanpa reruntuhan rumah di depan papan (tampilan lebih bersih)
    ("for(let h=0;h<12;h++){let p=this.createRuinedHouse(h%3),y=.075;", "for(let h=0;h<0;h++){let p=this.createRuinedHouse(h%3),y=.075;"),
    # jawaban salah: yang roboh pohon terdekat (rumah sudah tidak ada)
    ("v=Math.hypot(m-this.houseMesh.position.x,g-this.houseMesh.position.z);v<y&&(y=v,p=this.houseMesh)", "v=1/0"),
    # palem lebih besar -> cincin pohon sedikit menjauh agar tajuk tidak menutupi kisi
    ("_r=_t?h+.014:(f+.03)", "_r=_t?h+.05:(f+.03)"),
    # skala seimbang: semak ~0,9 kotak (dulu 1,9 kotak, lebih tinggi dari rumah);
    # 22 semak melingkari papan agar lingkungan tidak gundul
    ("for(let i=0;i<7;i++){const a=Math.PI*(.95+i*.185),r=.262;window.__arGlb(dm,\"../rotasi/Bush.glb\").then(sc=>{const c=sc.clone(!0);c.scale.setScalar(.034);",
     "for(let i=0;i<22;i++){const a=i*.2856+.15,r=.205+(i%4)*.034+(i%3)*.012;window.__arGlb(dm,\"../rotasi/Bush.glb\").then(sc=>{const c=sc.clone(!0);c.scale.setScalar(.016+(i%3)*.003);"),
]
TRANSLASI_TREE = ('createTree(e=0){/*ar-palm*/let t=new Yt;' + TRANSLASI_GLB_HELPER +
    'window.__arGlb(dm,"../rotasi/Palm.glb").then(sc=>{const c=sc.clone(!0);c.scale.setScalar(.62);t.add(c)}).catch(()=>{});return t}')
# Rumah merah & reruntuhan dihapus (hanya kandang ayam yang tampil): grup kosong
TRANSLASI_HOUSE = 'createHouse(){/*ar-nohouse*/return new Yt}'

# Anak ayam (Meshy "Fluffy Little Chick", 7.000 segitiga) menggantikan burung primitif
TRANSLASI_BIRD = ('createBird(){/*ar-chick*/let e=new Yt;' + TRANSLASI_GLB_HELPER +
    'window.__arGlb(dm,"./Chick.glb").then(sc=>{const c=sc.clone(!0);c.scale.setScalar(.044);e.add(c)}).catch(()=>{});return e}')

# Tempat telur (sarang) -> kandang ayam "Cozy Wooden Stable" (translasi/Coop.glb,
# 90 rb -> 12 rb segitiga). nestMesh diskalakan 0,2 oleh modul: kandang ~2,4 kotak
# lebar & ~1,8 kotak tinggi (lebih tinggi dari anak ayam), pintu menghadap kamera.
TRANSLASI_NEST = ('createNest(){/*ar-coop*/let e=new Yt;' + TRANSLASI_GLB_HELPER +
    'window.__arGlb(dm,"./Coop.glb").then(sc=>{const c=sc.clone(!0);c.scale.setScalar(.15);e.add(c)}).catch(()=>{});return e}')


def _replace_method(js, sig, new):
    st = js.find(sig)
    if st < 0:
        return js, False
    # akhir method: cari "}" penutup dengan menghitung kurung kurawal
    i = js.find("{", st); depth = 0
    while True:
        ch = js[i]
        if ch == "{": depth += 1
        elif ch == "}":
            depth -= 1
            if depth == 0: break
        i += 1
    if js[st:i + 1] == new:
        return js, False
    return js[:st] + new + js[i + 1:], True


def patch_translasi_scene() -> None:
    for path in glob.glob(os.path.join(PUBLIC, "translasi", "main-*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        changed = False
        for old, new in TRANSLASI_PATCHES:
            if old in js:
                js = js.replace(old, new); changed = True
        for sig, new in (("createTree(e=0){", TRANSLASI_TREE), ("createHouse(){", TRANSLASI_HOUSE), ("createBird(){", TRANSLASI_BIRD), ("createNest(){", TRANSLASI_NEST)):
            js, ch = _replace_method(js, sig, new); changed |= ch
        if changed:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(js)
            print("[3d]   translasi: guncangan lembut, rumah & palem dipasang")
        else:
            print("[3d]   translasi: adegan sudah diperbarui")


# --- Refleksi: rumah desa = cottage, pohon = palem ---
REFLEKSI_GLB_COMP = (
    'function __ArGlbR({url:u,position:p,scale:s,rot:r}){/*ar-glb-r*/const g=ue.useRef(null);'
    'ue.useEffect(()=>{let dead=!1,inst=null;window.__arGlbC=window.__arGlbC||{};'
    'const P=window.__arGlbC[u]||(window.__arGlbC[u]=new Promise((res,rej)=>new FF().load(u,x=>res(x.scene),void 0,rej)));'
    'P.then(sc=>{if(dead||!g.current)return;inst=sc.clone(!0);g.current.add(inst)}).catch(()=>{});'
    'return()=>{dead=!0;try{inst&&g.current&&g.current.remove(inst)}catch(e){}}},[u]);'
    'return q.jsxDEV("group",{ref:g,position:p,scale:s,rotation:[0,r||0,0]},void 0,!1,void 0,this)}'
)

# --- Refleksi: gerbang soal & pagar desa dari model "Overgrown Brick Wall" ---
REFLEKSI_WALL_GATE = (
    'function __ArWallGate({x:x,y0:y0,w:w,h:h,d:dd,build:b,opacity:op,collapsed:col}){/*ar-wall-gate*/'
    'const g=ue.useRef(null),inner=ue.useRef(null),mats=ue.useRef([]);'
    'ue.useEffect(()=>{let dead=!1,inst=null;window.__arGlbC=window.__arGlbC||{};const u="./Wall.glb";'
    'const P=window.__arGlbC[u]||(window.__arGlbC[u]=new Promise((res,rej)=>new FF().load(u,z=>res(z.scene),void 0,rej)));'
    'P.then(sc=>{if(dead||!inner.current)return;inst=sc.clone(!0);const ms=[];inst.traverse(m=>{if(m.isMesh){m.material=m.material.clone();ms.push(m.material)}});'
    'mats.current=ms;inner.current.add(inst);ap()}).catch(()=>{});'
    'return()=>{dead=!0;try{inst&&inner.current&&inner.current.remove(inst)}catch(e){}}},[]);'
    'const ap=()=>mats.current.forEach(m=>{m.transparent=op<.99;m.opacity=op;m.depthWrite=op>=.99;m.needsUpdate=!0});'
    'ue.useEffect(ap,[op]);'
    'Gi((st,dt)=>{if(!g.current)return;const k=Math.min(1,(dt||.016)*6),tb=Math.max(.001,b);'
    'g.current.scale.y+=(tb-g.current.scale.y)*k;g.current.visible=b>.001||g.current.scale.y>.02;'
    'const tr=col?-1.35:0;g.current.rotation.x+=(tr-g.current.rotation.x)*Math.min(1,(dt||.016)*3)});'
    'return q.jsxDEV("group",{ref:g,position:[x,y0,0],scale:[1,.001,1],children:q.jsxDEV("group",{ref:inner,scale:[w/1.822,h/1.534,dd/.67]},void 0,!1,void 0,this)},void 0,!1,void 0,this)}'
)
REFLEKSI_GATE_OLD = 'q.jsxDEV("group",{children:O.map((X,Z)=>q.jsxDEV(wJ,{position:X.position,args:X.args,materialProps:F,isLeft:e,isActive:e||X.yIndex<P/4*t,yIndex:X.yIndex,totalY:P,isCollapsed:s},Z,!1,{},this))},void 0,!1,{},this)'
REFLEKSI_GATE_NEW = 'q.jsxDEV(__ArWallGate,{x:R,y0:S,w:C,h:T,d:h,build:e?1:Math.min(1,t/4),opacity:e?1:Math.max(i,.35),collapsed:s},void 0,!1,void 0,this)'


# Bata satuan untuk gerbang soal (refleksi/Brick.glb, 1.200 segitiga)
REFLEKSI_BRICK_HELPER = (
    'function __arBrickInit(){/*ar-brick*/if(window.__arBrickP)return window.__arBrickP;'
    'window.__arBrickP=new Promise(res=>new FF().load("./Brick.glb",gl=>{let m=null;gl.scene.traverse(o=>{o.isMesh&&!m&&(m=o)});'
    'if(m){const g=m.geometry.clone();g.computeBoundingBox();const bb=g.boundingBox,cx=(bb.min.x+bb.max.x)/2,cy=(bb.min.y+bb.max.y)/2,cz=(bb.min.z+bb.max.z)/2;'
    'g.translate(-cx,-cy,-cz);window.__arBrick={geo:g,size:[bb.max.x-bb.min.x,bb.max.y-bb.min.y,bb.max.z-bb.min.z],mat:m.material,gc:{},mc:{}}}res(window.__arBrick)},void 0,()=>res(null)));'
    'return window.__arBrickP}'
    'function __arBrickParts(e,t){const B=window.__arBrick;if(!B)return null;'
    'const gk=e.map(v=>v.toFixed(3)).join(",");let g=B.gc[gk];if(!g){g=B.geo.clone();g.scale(e[0]/B.size[0],e[1]/B.size[1],e[2]/B.size[2]);B.gc[gk]=g}'
    'const mk=(t.color||"")+"|"+(t.opacity==null?1:t.opacity);let m=B.mc[mk];if(!m){m=B.mat.clone();'
    'if(t.color){const w=m.color.clone().set("#ffffff"),c=m.color.clone().set(t.color);m.color.copy(w.lerp(c,.32))}'
    'm.transparent=!!t.transparent;m.opacity=t.opacity==null?1:t.opacity;m.depthWrite=!t.transparent;B.mc[mk]=m}'
    'return [q.jsxDEV("primitive",{object:g,attach:"geometry"},"g"),q.jsxDEV("primitive",{object:m,attach:"material"},"m")]}'
)
REFLEKSI_BRICK_HOOK_OLD = 'function wJ({position:o,args:e,materialProps:t,isLeft:i,isActive:r,yIndex:s,totalY:f,isCollapsed:d}){'
REFLEKSI_BRICK_HOOK_NEW = ('function wJ({position:o,args:e,materialProps:t,isLeft:i,isActive:r,yIndex:s,totalY:f,isCollapsed:d}){'
    'const[__bv,__sbv]=ue.useState(window.__arBrick?1:0);ue.useEffect(()=>{window.__arBrick||__arBrickInit().then(()=>__sbv(1))},[]);')
REFLEKSI_BRICK_RENDER_NEW = 'q.jsxDEV("mesh",{ref:h,castShadow:!0,children:__arBrickParts(e,t)||[q.jsxDEV("boxGeometry",{args:e},void 0,!1,void 0,this),q.jsxDEV("meshStandardMaterial",{...t},void 0,!1,void 0,this)]},void 0,!1,void 0,this)}'


def patch_refleksi_wallgate() -> None:
    """Soal Refleksi = tembok bata (Overgrown Brick Wall) yang direfleksikan; tanpa gapura."""
    for path in glob.glob(os.path.join(PUBLIC, "refleksi", "assets", "index-D*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        changed = False
        # komponen tembok soal
        if "function __ArWallGate(" not in js:
            a = js.find("function t4(")
            js = js[:a] + REFLEKSI_WALL_GATE + js[a:]; changed = True
        else:
            a = js.find("function __ArWallGate("); b = js.find("function ", a + 20)
            if js[a:b] != REFLEKSI_WALL_GATE:
                js = js[:a] + REFLEKSI_WALL_GATE + js[b:]; changed = True
        if REFLEKSI_GATE_OLD in js:
            js = js.replace(REFLEKSI_GATE_OLD, REFLEKSI_GATE_NEW); changed = True
        # gapura dihilangkan: pintu kayu & balok atas/bawah pada objek soal
        for pat in ("q.jsxDEV(AJ,{position:[R,D,h/2+.02]", 'q.jsxDEV("mesh",{position:[R,M+.08,0]', 'q.jsxDEV("mesh",{position:[R,S-.08,0]'):
            if pat in js and ("!1&&" + pat) not in js:
                js = js.replace(pat, "!1&&" + pat, 1); changed = True
        if changed:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(js)
            print("[3d]   refleksi: soal tembok bata (tanpa gapura) dipasang")
        else:
            print("[3d]   refleksi: soal tembok bata sudah terpasang")

# --- Refleksi: pekerja = model "Safety Supervisor" ber-rig (refleksi/Worker.glb) ---
# Lengan mengikuti rotasi lengan dari logika permainan, kaki melangkah sesuai kecepatan.
REFLEKSI_WORKER_COMP = 'function __ArWorker({armL:aL,armR:aR,body:bd}){/*ar-worker*/const g=ue.useRef(null),bn=ue.useRef(null),st=ue.useRef({ph:0,px:null});ue.useEffect(()=>{let dead=!1,sc=null;new FF().load("./Worker.glb",gl=>{if(dead||!g.current)return;sc=gl.scene;const b={};sc.traverse(o=>{o.isBone&&(b[o.name]=o);o.isMesh&&(o.castShadow=!0,o.frustumCulled=!1)});bn.current=b;g.current.add(sc)},void 0,()=>{});return()=>{dead=!0;try{sc&&g.current&&g.current.remove(sc)}catch(e){}}},[]);const Q=(o,a,c)=>{const sa=Math.sin(a/2),ca=Math.cos(a/2),sb=Math.sin(c/2),cb=Math.cos(c/2);o.quaternion.set(sa*cb,-sa*sb,ca*sb,ca*cb)};Gi((s0,dt)=>{const b=bn.current;if(!b)return;dt=Math.min(dt||.016,.05);const al=aL&&aL.current?aL.current.rotation.x:0,ar=aR&&aR.current?aR.current.rotation.x:0;Q(b.upperArmL,al,1.25);Q(b.upperArmR,ar,-1.25);Q(b.foreArmL,0,.12);Q(b.foreArmR,0,-.12);const S=st.current,p=bd&&bd.current?bd.current.position:null;let sp=0,fly=!1;if(p){if(S.px){sp=Math.hypot(p.x-S.px[0],p.z-S.px[2])/dt}S.px=[p.x,p.y,p.z];fly=p.y>.25}const walk=!fly&&sp>.25;S.ph+=walk?dt*Math.min(12,4+sp*3):0;S.w=(S.w||0)+((walk?1:0)-(S.w||0))*Math.min(1,dt*8);const w=S.w,ph=S.ph,lift=fly?.35:0;Q(b.thighL,(.55*Math.sin(ph))*w-lift,0);Q(b.thighR,(-.55*Math.sin(ph))*w-lift,0);Q(b.shinL,Math.max(0,-.9*Math.sin(ph+.6))*w+lift*1.4,0);Q(b.shinR,Math.max(0,.9*Math.sin(ph+.6))*w+lift*1.4,0)});return q.jsxDEV("group",{ref:g,scale:.95},void 0,!1,void 0,this)}'
REFLEKSI_BUILDER_JSX2 = 'q.jsxDEV("group",{ref:e,position:[2.8,0,4.6],children:(()=>{/*ar-worker-jsx*/const J=(tt,pp,kk)=>q.jsxDEV(tt,pp,kk,!0),M=(gg,aa,pos,mat,xx)=>J("mesh",Object.assign({position:pos,children:[J(gg,{args:aa}),J(mat.basic?"meshBasicMaterial":"meshStandardMaterial",mat.p)]},xx||{}));return J("group",{scale:1.3,children:[M("circleGeometry",[.42,24],[0,.012,0],{basic:1,p:{color:"#000000",transparent:!0,opacity:.28,depthWrite:!1}},{rotation:[-Math.PI/2,0,0]}),J(__ArWorker,{armL:t,armR:i,body:e}),J("group",{ref:t,position:[-.23,1.3,-.07]}),J("group",{ref:i,position:[.23,1.3,-.07]}),d&&J("group",{position:[0,1.05,-.26],children:[M("cylinderGeometry",[.1,.1,.5,10],[-.14,0,0],{p:{color:"#475a7c",metalness:.6,roughness:.35}}),M("cylinderGeometry",[.1,.1,.5,10],[.14,0,0],{p:{color:"#475a7c",metalness:.6,roughness:.35}}),M("coneGeometry",[.1,.3,10],[-.14,-.32,0],{p:{color:"#ffae3d",emissive:"#f59a1b",emissiveIntensity:1.2}},{rotation:[Math.PI,0,0]}),M("coneGeometry",[.1,.3,10],[.14,-.32,0],{p:{color:"#ffae3d",emissive:"#f59a1b",emissiveIntensity:1.2}},{rotation:[Math.PI,0,0]})]}),J("mesh",{ref:r,position:[0,1.22,.5],visible:!1,children:[J("boxGeometry",{args:[.46,.2,.36]}),J("meshStandardMaterial",{color:"#b4553a",roughness:.85})]})].filter(Boolean)})})()})}'


def patch_refleksi_worker() -> None:
    for path in glob.glob(os.path.join(PUBLIC, "refleksi", "assets", "index-D*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        changed = False
        if "function __ArWorker(" not in js:
            a = js.find("function TJ({progress:o})")
            js = js[:a] + REFLEKSI_WORKER_COMP + js[a:]; changed = True
        else:
            a = js.find("function __ArWorker("); b = js.find("function ", a + 20)
            if js[a:b] != REFLEKSI_WORKER_COMP:
                js = js[:a] + REFLEKSI_WORKER_COMP + js[b:]; changed = True
        fn = js.find("function TJ({progress:o})")
        st = js.find('q.jsxDEV("group",{ref:e,position:[2.8,0,4.6],children:(()=>{', fn)
        en = js.find("function ", fn + 30)
        if 0 <= st < en and js[st:en] != REFLEKSI_BUILDER_JSX2:
            js = js[:st] + REFLEKSI_BUILDER_JSX2 + js[en:]; changed = True
        if changed:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(js)
            print("[3d]   refleksi: pekerja Safety Supervisor dipasang")
        else:
            print("[3d]   refleksi: pekerja Safety Supervisor sudah terpasang")

# --- Koordinat: burung = model "Sunny Skybird" dengan kepakan sayap (bird/Bird.glb) ---
# Bundel ini tidak memiliki GLTFLoader, jadi GLB dibaca langsung (pembaca kecil)
# dan sayap digerakkan dengan skinning CPU (bahu & ujung sayap) mengikuti nilai
# kepakan dari logika permainan (cepat saat terbang, diam saat hinggap, cepat saat marah).
BIRD_MODEL_COMP = 'function __arParseGLB(buf){/*ar-bird-glb*/const dv=new DataView(buf);let off=12,json=null,bin=null;while(off<buf.byteLength){const ln=dv.getUint32(off,!0),ty=dv.getUint32(off+4,!0);if(ty===0x4E4F534A)json=JSON.parse(new TextDecoder().decode(new Uint8Array(buf,off+8,ln)));else bin=buf.slice(off+8,off+8+ln);off+=8+ln}const T={5126:Float32Array,5123:Uint16Array,5125:Uint32Array,5121:Uint8Array},N={SCALAR:1,VEC2:2,VEC3:3,VEC4:4};const A=i=>{const a=json.accessors[i],bv=json.bufferViews[a.bufferView],C=T[a.componentType],n=a.count*N[a.type];return new C(bin.slice((bv.byteOffset||0)+(a.byteOffset||0),(bv.byteOffset||0)+(a.byteOffset||0)+n*C.BYTES_PER_ELEMENT))};const pr=json.meshes[0].primitives[0],at=pr.attributes;const img=i=>new Promise((res,rej)=>{const im=json.images[i],bv=json.bufferViews[im.bufferView],u=URL.createObjectURL(new Blob([bin.slice(bv.byteOffset||0,(bv.byteOffset||0)+bv.byteLength)],{type:im.mimeType}));const I=new Image();I.onload=()=>res(I);I.onerror=rej;I.src=u});const mat=json.materials[pr.material]||{},pb=mat.pbrMetallicRoughness||{},ti=t=>t?json.textures[t.index].source:null;const bi=ti(pb.baseColorTexture),ni=ti(mat.normalTexture);return Promise.all([bi!=null?img(bi):null,ni!=null?img(ni):null]).then(([bc,nm])=>{const pos=A(at.POSITION),nor=A(at.NORMAL),J=A(at.JOINTS_0),W=A(at.WEIGHTS_0),n=pos.length/3;const wv=new Float32Array(n*4);for(let v=0;v<n;v++)for(let k=0;k<4;k++){const j=J[v*4+k],w=W[v*4+k];if(j>=2&&j<=5)wv[v*4+j-2]+=w}return{pos:pos,base:pos.slice(),nor:nor,nbase:nor.slice(),uv:A(at.TEXCOORD_0),idx:A(pr.indices),wv:wv,bc:bc,nm:nm,n:n}})}function __arBirdDeform(d,f){const a=f*1.35,a2=a*.55,P=[[-.30,.55,-a],[-.62,.62,-a2],[.30,.55,a],[.62,.62,a2]],pos=d.pos,b=d.base,nr=d.nor,nb=d.nbase,wv=d.wv;for(let side=0;side<2;side++){const p1=P[side*2],p2=P[side*2+1],c1=Math.cos(p1[2]),s1=Math.sin(p1[2]),c2=Math.cos(p2[2]),s2=Math.sin(p2[2]);for(let v=0;v<d.n;v++){const w1=wv[v*4+side*2],w2=wv[v*4+side*2+1];if(w1+w2<1e-4)continue;const x=b[v*3],y=b[v*3+1],z=b[v*3+2];let x1=x-p1[0],y1=y-p1[1];const v1x=c1*x1-s1*y1+p1[0],v1y=s1*x1+c1*y1+p1[1];let x2=x-p2[0],y2=y-p2[1];let t2x=c2*x2-s2*y2+p2[0]-p1[0],t2y=s2*x2+c2*y2+p2[1]-p1[1];const v2x=c1*t2x-s1*t2y+p1[0],v2y=s1*t2x+c1*t2y+p1[1];const w0=1-w1-w2;pos[v*3]=w0*x+w1*v1x+w2*v2x;pos[v*3+1]=w0*y+w1*v1y+w2*v2y;pos[v*3+2]=z;const ang=w1*p1[2]+w2*(p1[2]+p2[2]),ca=Math.cos(ang),sa=Math.sin(ang),nx=nb[v*3],ny=nb[v*3+1];nr[v*3]=ca*nx-sa*ny;nr[v*3+1]=sa*nx+ca*ny}}}function __ArBirdModel({wings:w,angry:ag}){const[d,sd]=He.useState(window.__arBirdD||null),geo=He.useRef(null);He.useEffect(()=>{if(d)return;let dead=!1;(window.__arBirdP||(window.__arBirdP=fetch("./Bird.glb").then(r=>r.arrayBuffer()).then(__arParseGLB))).then(x=>{window.__arBirdD=x;dead||sd(x)}).catch(e=>console.warn("Bird.glb gagal dimuat",e));return()=>{dead=!0}},[]);MA(()=>{if(!d||!geo.current)return;const f=w&&w.current&&w.current.children[0]?w.current.children[0].rotation.z:0;if(Math.abs(f-(d.lf||0))<1e-4&&d.lf!==void 0)return;d.lf=f;__arBirdDeform(d,f);const g=geo.current;g.attributes.position&&(g.attributes.position.needsUpdate=!0);g.attributes.normal&&(g.attributes.normal.needsUpdate=!0)});if(!d)return null;const mk=[K.jsxDEV("bufferAttribute",{attach:"attributes-position",args:[d.pos,3]},"p"),K.jsxDEV("bufferAttribute",{attach:"attributes-normal",args:[d.nor,3]},"n"),K.jsxDEV("bufferAttribute",{attach:"attributes-uv",args:[d.uv,2]},"u"),K.jsxDEV("bufferAttribute",{attach:"index",args:[d.idx,1]},"i")];const tx=[d.bc&&K.jsxDEV("texture",{attach:"map",image:d.bc,flipY:!1,colorSpace:"srgb",needsUpdate:!0},"m"),d.nm&&K.jsxDEV("texture",{attach:"normalMap",image:d.nm,flipY:!1,needsUpdate:!0},"nm")].filter(Boolean);return K.jsxDEV("mesh",{castShadow:!0,frustumCulled:!1,position:[0,-.45,0],scale:.86,children:[K.jsxDEV("bufferGeometry",{ref:geo,children:mk},"g"),K.jsxDEV("meshStandardMaterial",{color:ag?"#ff9c9c":"#ffffff",roughness:.85,children:tx},"mt")]},void 0,!0,void 0,this)}'
BIRD_INNER_START = 'K.jsxDEV("group",{scale:[.42,.42,.42],rotation:[0,Math.PI,0],children:['
BIRD_INNER_NEW = ('K.jsxDEV("group",{rotation:[0,Math.PI,0],children:[K.jsxDEV("group",{ref:n,visible:!1,children:[K.jsxDEV("group",{},"a"),K.jsxDEV("group",{},"b")]},"w"),'
    'K.jsxDEV("group",{ref:i,visible:!1},"k"),K.jsxDEV(__ArBirdModel,{wings:n,angry:e},"m")]},void 0,!0,void 0,this)')


def _match_paren(js, start):
    """Indeks penutup ')' untuk pemanggilan yang dimulai di start (melewati string)."""
    i = js.find("(", start); depth = 0; q = None
    while i < len(js):
        ch = js[i]
        if q:
            if ch == "\\": i += 2; continue
            if ch == q: q = None
        elif ch in "\"'`": q = ch
        elif ch == "(": depth += 1
        elif ch == ")":
            depth -= 1
            if depth == 0: return i
        i += 1
    return -1


def patch_bird_model() -> None:
    for path in glob.glob(os.path.join(PUBLIC, "bird", "assets", "index-*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        changed = False
        if "function __arParseGLB(" not in js:
            a = js.find("function pj({targetPosition:r,isAngry:e})")
            js = js[:a] + BIRD_MODEL_COMP + js[a:]; changed = True
        else:
            a = js.find("function __arParseGLB("); b = js.find("function pj({targetPosition:r,isAngry:e})")
            if js[a:b] != BIRD_MODEL_COMP:
                js = js[:a] + BIRD_MODEL_COMP + js[b:]; changed = True
        st = js.find(BIRD_INNER_START)
        if st >= 0:
            en = _match_paren(js, st)
            js = js[:st] + BIRD_INNER_NEW + js[en + 1:]; changed = True
        if changed:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(js)
            print("[3d]   bird: burung Sunny Skybird (kepak sayap) dipasang")
        else:
            print("[3d]   bird: burung Sunny Skybird sudah terpasang")

# --- Koordinat: gunung diganti pohon bersarang "Nestled Beginnings" (bird/Nest.glb) ---
# Sarang tepat berada di titik koordinat sasaran; puncak palsu menjadi pohon
# bersarang pengecoh yang tampak sama persis. Burung mendarat di ketinggian
# sarang bila jawabannya tepat. Rumput kerucut dihapus (lantai rumput), pohon
# bulat -> semak "Blossom Bush", pohon kerucut -> kelapa (rotasi/Palm.glb, maks.
# 8 pohon dekorasi agar ringan di HP). Pemuat GLB statis memakai kelas three bawaan bundel
# (Mesh Oi, BufferGeometry ir, MeshStandardMaterial PO, Texture Ei, BufferAttribute Ni).
BIRD_NEST_H = 1.66         # tinggi sarang (pohon diskalakan 1,8; sarang di y 0,92 model)
BIRD_GLB_HELPER = (
    'function __arStaticGLB(url){/*ar-static-glb*/window.__arSGC=window.__arSGC||{};'
    'return window.__arSGC[url]||(window.__arSGC[url]=fetch(url).then(r=>r.arrayBuffer()).then(buf=>{'
    'const dv=new DataView(buf);let off=12,json=null,bin=null;while(off<buf.byteLength){const ln=dv.getUint32(off,!0),ty=dv.getUint32(off+4,!0);'
    'if(ty===0x4E4F534A)json=JSON.parse(new TextDecoder().decode(new Uint8Array(buf,off+8,ln)));else bin=buf.slice(off+8,off+8+ln);off+=8+ln}'
    'const T={5126:Float32Array,5123:Uint16Array,5125:Uint32Array,5121:Uint8Array},N={SCALAR:1,VEC2:2,VEC3:3,VEC4:4};'
    'const A=i=>{const a=json.accessors[i],bv=json.bufferViews[a.bufferView],C=T[a.componentType],n=a.count*N[a.type],o=(bv.byteOffset||0)+(a.byteOffset||0);return new C(bin.slice(o,o+n*C.BYTES_PER_ELEMENT))};'
    'const pr=json.meshes[0].primitives[0],at=pr.attributes;'
    'const img=i=>new Promise((res,rej)=>{const im=json.images[i],bv=json.bufferViews[im.bufferView],u=URL.createObjectURL(new Blob([bin.slice(bv.byteOffset||0,(bv.byteOffset||0)+bv.byteLength)],{type:im.mimeType}));const I=new Image();I.onload=()=>res(I);I.onerror=rej;I.src=u});'
    'const mat=json.materials[pr.material]||{},pb=mat.pbrMetallicRoughness||{},ti=t=>t?json.textures[t.index].source:null,bi=ti(pb.baseColorTexture),ni=ti(mat.normalTexture);'
    'return Promise.all([bi!=null?img(bi):null,ni!=null?img(ni):null]).then(([bc,nm])=>{const g=new ir;'
    'g.setAttribute("position",new Ni(A(at.POSITION),3));g.setAttribute("normal",new Ni(A(at.NORMAL),3));at.TEXCOORD_0!=null&&g.setAttribute("uv",new Ni(A(at.TEXCOORD_0),2));'
    'g.setIndex(new Ni(A(pr.indices),1));g.computeBoundingSphere();const m=new PO({roughness:.9,metalness:0});'
    'const tx=(im,sr)=>{const t=new Ei(im);t.flipY=!1;sr&&(t.colorSpace="srgb");t.needsUpdate=!0;return t};bc&&(m.map=tx(bc,!0));nm&&(m.normalMap=tx(nm,!1));'
    'const me=new Oi(g,m);me.castShadow=!0;me.receiveShadow=!0;return me})}))}'
    'function __ArGlbInst({url:u,position:p,scale:s=1,rotation:ro=0,inner:ip,hideAr:ha,shadow:sh=!0}){'
    'const g=He.useRef(null);He.useEffect(()=>{let dead=!1,inst=null;'
    '__arStaticGLB(u).then(me=>{if(dead||!g.current)return;inst=me.clone();inst.castShadow=sh;ip&&inst.position.set(ip[0],ip[1],ip[2]);g.current.add(inst)})'
    '.catch(err=>console.warn(u+" gagal dimuat",err));return()=>{dead=!0;try{inst&&g.current&&g.current.remove(inst)}catch(err){}}},[u]);'
    'MA(()=>{ha&&g.current&&(g.current.visible=!window.__arCameraActive&&!window.location.search.includes("marker=1"))});'
    'return K.jsxDEV("group",{ref:g,position:p,scale:s,rotation:[0,ro,0]},void 0,!1,void 0,this)}'
    'function __ArBushB({position:r,scale:e}){return K.jsxDEV(__ArGlbInst,{url:"../rotasi/Bush.glb",position:r,scale:e*.62,rotation:r[0]*3.1+r[2],shadow:!1},void 0,!1,void 0,this)}'
    'function __ArPalmB({position:r,scale:e}){return K.jsxDEV(__ArGlbInst,{url:"../rotasi/Palm.glb",position:r,scale:e*5,rotation:r[0]*2.7+r[2]*1.3},void 0,!1,void 0,this)}'
)
BIRD_PEAK_FN = (
    'function pz({position:r,isTarget:e,lowSpecMode:t}){/*ar-nest-tree*/'
    'const h=Math.abs(Math.sin(r[0]*12.9898+r[2]*78.233))*1e4%1;'
    'return K.jsxDEV("group",{position:r,userData:{arTarget:!!e},rotation:[0,h*Math.PI*2,0],children:K.jsxDEV(__ArGlbInst,{url:"./Nest.glb",scale:1.8,inner:[-.3,0,-.07]},void 0,!1,void 0,this)},void 0,!1,void 0,this)}'
)
BIRD_GRASS_FN = (
    'function Vpe({position:r,scale:e,lowSpecMode:t}){/*ar-grass-floor*/return null}'   # lantai rumput dipasang ar-polyfill.js
)
BIRD_NEST_REPS = [
    # pohon bersarang dibesarkan (1,3 -> 1,8): bundle lama ikut diperbarui
    ('Math.hypot(r-h,e-d)<=.6&&(c=1.2)}', 'Math.hypot(r-h,e-d)<=.6&&(c=%s)}' % BIRD_NEST_H),
    # tinggi pendaratan: sarang di pohon (radius 0,6) atau tanah
    ('ay=(r,e,t,n,i=[])=>{const a=$U();let c=0;const f=(h,d)=>{const g=r-h,v=e-d,y=Math.sqrt(g*g+v*v);if(y<=2){const w=1.9*(1-y/2);w>c&&(c=w)}};',
     'ay=(r,e,t,n,i=[])=>{const a=$U();let c=0;const f=(h,d)=>{Math.hypot(r-h,e-d)<=.6&&(c=%s)};' % BIRD_NEST_H),
    # pohon kecil & rumput selalu di tanah, tidak menempel di pohon bersarang
    ('t&&t.map((v,y)=>K.jsxDEV(Hpe,{position:[v.x,ay(v.x,v.z,r.x,r.z,e),v.z]',
     't&&t.filter(v=>[r,...(e||[])].every(q=>!q||Math.hypot(v.x-q.x,v.z-q.z)>1.4)).slice(0,8).map((v,y)=>K.jsxDEV(Hpe,{position:[v.x,0,v.z]'),
    ('!h&&n&&n.map((v,y)=>K.jsxDEV(Vpe,{position:[v.x,ay(v.x,v.z,r.x,r.z,e),v.z]',
     '!h&&n&&n.filter(v=>[r,...(e||[])].every(q=>!q||Math.hypot(v.x-q.x,v.z-q.z)>1.2)).slice(0,16).map((v,y)=>K.jsxDEV(Vpe,{position:[v.x,0,v.z]'),
    # pohon bulat (tipe 1) -> semak Blossom Bush, pohon kerucut -> kelapa (Palm.glb)
    ('function Hpe({position:r,scale:e,type:t,lowSpecMode:n}){const i=He.useRef(null);',
     'function Hpe(p){/*ar-bush-disp*/return K.jsxDEV(p.type===1?__ArBushB:__ArPalmB,{position:p.position,scale:p.scale},void 0,!1,void 0,this)}function __HpeOrig({position:r,scale:e,type:t,lowSpecMode:n}){const i=He.useRef(null);'),
    # sarang pilihan siswa tidak digambar dobel bila jatuh di sarang pohon
    ('{position:r,ref:t,children:[K.jsxDEV("mesh",{rotation:[Math.PI/2,0,0],position:[0,.025,0]',
     '{position:r,ref:t,visible:!!e||!(r[1]>.5),children:[K.jsxDEV("mesh",{rotation:[Math.PI/2,0,0],position:[0,.025,0]'),
    # selalu ada pohon pengecoh (mudah 2) & tidak saling menumpuk
    ('Se==="mudah"&&(de=5,Le=0)', 'Se==="mudah"&&(de=5,Le=2)'),
    ('for(let Dt=0;Dt<Le;Dt++)Me.push({x:Y(de),z:Y(de)});',
     'for(let Dt=0,_g=0;Dt<Le&&_g<300;_g++){const _p={x:Y(de),z:Y(de)};if(Math.hypot(_p.x-ee,_p.z-ue)<2.5||Me.some(q=>Math.hypot(q.x-_p.x,q.z-_p.z)<2.5))continue;Me.push(_p);Dt++}'),
    ('meleset ${Ze.toFixed(1)}m dari puncak tebing target', 'meleset ${Ze.toFixed(1)}m dari sarang di pohon sasaran'),
    # teks cerita/petunjuk: gunung -> pohon bersarang
    ('"Di tebing tertinggi pegunungan berbatu, "', '"Di hutan yang penuh pohon bersarang, "'),
    ('"Tingkatan Medan (Gunung)"', '"Tingkat Kesulitan (Pohon Pengecoh)"'),
    ('"Medan Pegunungan (Tingkat Kesulitan)"', '"Tingkat Kesulitan (Jumlah Pohon Pengecoh)"'),
    ('kerapatan pohon/rumput, resolusi tebing, dan', 'kerapatan pohon/semak, resolusi tanah, dan'),
    # kisi koordinat terlihat di atas lantai rumput (30x30 = area soal, bukan tak hingga)
    ('!1&&K.jsxDEV(Lne,{position:[0,-.3+.004,0],infiniteGrid:!0,fadeDistance:isAr?30:150,sectionColor:"#403029",cellColor:"#8f7a6f"}',
     'K.jsxDEV(Lne,{position:[0,.006,0],args:[30,30],infiniteGrid:!1,cellSize:1,sectionSize:5,cellThickness:1.1,sectionThickness:1.6,fadeDistance:isAr?60:140,fadeStrength:1,sectionColor:"#24320f",cellColor:"#33461a"}'),
    # kisi koordinat kuning terang (kontras di atas rumput hijau & tanah cokelat);
    # garis tiap 5 satuan jingga agar mudah dihitung
    ('cellThickness:1.1,sectionThickness:1.6,fadeDistance:isAr?60:140,fadeStrength:1,sectionColor:"#24320f",cellColor:"#33461a"}',
     'cellThickness:1.35,sectionThickness:2.1,fadeDistance:isAr?60:140,fadeStrength:1,sectionColor:"#ff9800",cellColor:"#ffe14d"}'),
    # burung yang sudah di sarang berdiri tegak (kemiringan menukik dinetralkan)
    ('else a.current=!0,t.current.rotation.y=Math.sin(h*(e?15:2))*(e?.5:.2)',
     'else a.current=!0,t.current.rotation.x*=Math.max(0,1-6*f),t.current.rotation.z*=Math.max(0,1-6*f),t.current.rotation.y=Math.sin(h*(e?15:2))*(e?.5:.2)'),
]


def patch_bird_nest() -> None:
    for path in glob.glob(os.path.join(PUBLIC, "bird", "assets", "index-*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        changed = []
        st = js.find("function __arStaticGLB(")
        pz = js.find("function pz(")
        if pz < 0:
            print("[3d]   bird: PERINGATAN komponen gunung tidak ditemukan", file=sys.stderr); continue
        if st < 0:
            js = js[:pz] + BIRD_GLB_HELPER + js[pz:]; changed.append("helper")
        elif js[st:pz] != BIRD_GLB_HELPER:
            js = js[:st] + BIRD_GLB_HELPER + js[pz:]; changed.append("helper")
        for sig, new in (("function pz({position:r,isTarget:e,lowSpecMode:t})", BIRD_PEAK_FN),
                         ("function Vpe({position:r,scale:e,lowSpecMode:t})", BIRD_GRASS_FN)):
            a = js.find(sig); b = js.find("function ", a + 20)
            if a < 0 or b < 0:
                print("[3d]   bird: PERINGATAN " + sig[:14] + " tidak ditemukan", file=sys.stderr); continue
            if js[a:b] != new:
                js = js[:a] + new + js[b:]; changed.append(sig[9:12])
        for old, new in BIRD_NEST_REPS:
            if old in js:
                js = js.replace(old, new); changed.append(old[:18])
        if changed:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(js)
            print("[3d]   bird: pohon bersarang & pengecoh dipasang: " + ", ".join(changed))
        else:
            print("[3d]   bird: pohon bersarang & pengecoh sudah terpasang")
    if not os.path.exists(os.path.join(PUBLIC, "bird", "Nest.glb")):
        print("[3d]   bird: PERINGATAN bird/Nest.glb tidak ada", file=sys.stderr)


# --- Keragaman kuis ---------------------------------------------------------
# Refleksi: 5 level bawaannya tetap (koordinat sama tiap kali). Saat modul
# dibuka, tiap level digeser acak (searah sumbu cermin dan/atau menjauh-
# mendekat), jarak ke cermin min. 1, semua titik & bayangan tetap di kisi
# (|x|<=9, 0<=y<=8). Kunci jawaban dihitung ulang dengan rumus refleksi
# masing-masing & koordinat di teks soal diganti. Sumbu cermin (dibaca v5()
# dari teks) tidak berubah; tembok 3D (t4) dibangun dari titik-titik ini.
REFLEKSI_VARY_FN = (
    'function __arReflVary(L){/*ar-refl-vary*/try{const R=(a,b)=>a+Math.floor(Math.random()*(b-a+1));'
    'L.forEach(q=>{const e=(q.reflectionType+" "+q.text).toLowerCase(),P=q.targets.map(t=>({x:t.point.x,y:t.point.y}));let ref,chk,mv;'
    'if(e.includes("y = x")){ref=p=>({x:p.y,y:p.x});mv=()=>[R(-1,3),R(-1,3)];chk=()=>!0}'
    r'else{const mx=e.match(/x\s*=\s*(-?\d+)/),my=e.match(/garis y\s*=\s*(-?\d+)/);'
    'if(mx&&!my){const h=+mx[1],sd=Math.sign(P[0].x-h);ref=p=>({x:2*h-p.x,y:p.y});mv=()=>[R(-2,2),R(-1,2)];'
    'chk=Q=>Q.every(p=>Math.sign(p.x-h)===sd&&Math.abs(p.x-h)>=1)}'
    'else if(my){const k=+my[1],sd=Math.sign(P[0].y-k);ref=p=>({x:p.x,y:2*k-p.y});mv=()=>[R(-3,3),R(-1,1)];'
    'chk=Q=>Q.every(p=>Math.sign(p.y-k)===sd&&Math.abs(p.y-k)>=1)}else return}'
    'const inb=p=>Math.abs(p.x)<=9&&p.y>=0&&p.y<=8;'
    'for(let n=0;n<60;n++){const[dx,dy]=mv();if(!dx&&!dy)continue;const Q=P.map(p=>({x:p.x+dx,y:p.y+dy})),A=Q.map(ref);'
    'if(!chk(Q)||!Q.every(inb)||!A.every(inb))continue;'
    'q.targets.forEach((t,i)=>{t.point={x:Q[i].x,y:Q[i].y};t.correctAnswer=A[i]});'
    'const M={};q.targets.forEach(t=>{M[t.label.replace("\'","")]=t.point});'
    r'q.text=q.text.replace(/([ABCD])\((-?\d+),\s*(-?\d+)\)/g,(z,l)=>M[l]?l+"("+M[l].x+", "+M[l].y+")":z);break}})}catch(err){}return L}'
)
QUIZ_PATCHES = [
    # Translasi: soal pertama selalu (-3,-2) -> (4,3); kini ikut diacak
    ("translasi", "main-*.js", "userAnswer=kt({a:0,b:0});resetGame(){",
     "userAnswer=kt({a:0,b:0});_arFirst=this.nextBird();resetGame(){"),
    # Rotasi: sudut tidak sama dua soal berturut-turut
    ("rotasi", "assets/index-*.js", "w3=c=>{const e=[90,180,270],t=e[Math.floor(Math.random()*e.length)];",
     "w3=c=>{const e=[90,180,270].filter(q=>q!==window.__arRotLast),t=window.__arRotLast=e[Math.floor(Math.random()*e.length)];"),
    # Dilatasi: pusat gajah 1..4 (bukan hanya 2/4) x k 2/3 = 32 soal; tidak mengulang soal sebelumnya
    ("dilatasi", "assets/index-*.js",
     "yt=()=>{const Ae=(Math.floor(Math.random()*2)+1)*2,Qe=(Math.floor(Math.random()*2)+1)*2,ze=[2,3],ft=ze[Math.floor(Math.random()*ze.length)];f({x:Ae,y:Qe,k:ft})",
     "yt=()=>{let Ae,Qe,ft,_n=0;do{Ae=Math.floor(Math.random()*4)+1,Qe=Math.floor(Math.random()*4)+1,ft=[2,3][Math.floor(Math.random()*2)]}while(_n++<30&&d&&d.x===Ae&&d.y===Qe&&d.k===ft);f({x:Ae,y:Qe,k:ft})"),
    # Refleksi: level diacak saat modul dibuka
    ("refleksi", "assets/index-D*.js", "const $T=[{id:1,title:", REFLEKSI_VARY_FN + "const $T=[{id:1,title:"),
    ("refleksi", "assets/index-D*.js",
     'Untuk h = -1: x\' = 2(-1) - x = -2 - x."}];',
     'Untuk h = -1: x\' = 2(-1) - x = -2 - x."}];__arReflVary($T);'),
]


def patch_quiz_variety() -> None:
    for module, pattern, old, new in QUIZ_PATCHES:
        for path in glob.glob(os.path.join(PUBLIC, module, pattern)):
            with open(path, encoding="utf-8") as fh:
                js = fh.read()
            if new in js:
                print(f"[kuis] {module}: sudah terpasang ({old[:30]!r})"); continue
            if old not in js:
                print(f"[kuis] {module}: PERINGATAN pola tidak ditemukan ({old[:40]!r})", file=sys.stderr); continue
            js = js.replace(old, new, 1)
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(js)
            print(f"[kuis] {module}: keragaman soal dipasang ({old[:30]!r})")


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


def patch_asset_polish() -> None:
    for module, pattern, old, new in ASSET_POLISH:
        if old == new:
            continue
        for path in glob.glob(os.path.join(PUBLIC, module, pattern)):
            with open(path, encoding="utf-8") as fh:
                js = fh.read()
            # Lewati bila hasil penggantian sudah ada (agar aman dijalankan ulang
            # untuk pola yang teks barunya memuat teks lama).
            if new in js and old in new:
                n = 0
            else:
                n = js.count(old)
            if n:
                js = js.replace(old, new)
                with open(path, "w", encoding="utf-8") as fh:
                    fh.write(js)
            print(f"[3d]   {os.path.relpath(path, PUBLIC)}: {old[:44]!r} x{n}")


# Teks soal Refleksi disesuaikan dengan objek baru (tembok desa); angka & jawaban tetap
# --- Refleksi: emulator WebXR (iwer + 5 ruangan 3D, ~5,9 MB) dihapus ---
# Hanya dimuat bila perangkat TIDAK mendukung WebXR; ar-polyfill.js selalu
# menjawab "didukung", jadi kode ini tak pernah jalan. Impor dinamisnya diganti
# agar file emulate-*.js & ruangannya bisa dihapus dari APK.
REFLEKSI_NO_EMULATOR = [
    ('const{emulate:s}=await hq(async()=>{const{emulate:h}=await import("./emulate-CG5iY9ND.js");return{emulate:h}},[],import.meta.url);'
     'return t&&window.alert("emulator started"),o.setState({emulator:s(e===!0?"metaQuest3":e)}),!0}',
     '/*ar-no-emulator*/return!1}'),
    # bata tembok: elemen cadangan (sebelum model bata dimuat) diberi key
    # (peringatan React "unique key" tiap bata = ratusan pesan di HP)
    ('children:__arBrickParts(e,t)||[q.jsxDEV("boxGeometry",{args:e},void 0,!1,void 0,this),q.jsxDEV("meshStandardMaterial",{...t},void 0,!1,void 0,this)]',
     'children:__arBrickParts(e,t)||[q.jsxDEV("boxGeometry",{args:e},"g",!1,void 0,this),q.jsxDEV("meshStandardMaterial",{...t},"m",!1,void 0,this)]'),
]


# --- Refleksi: animasi memasang tembok bata lebih rapi ---
# Dulu satu baris bata jatuh BERSAMAAN dari ketinggian 5 dan muncul dari skala
# 0 (meletup). Kini bata dipasang satu per satu kiri -> kanan, baris demi
# baris dari bawah, turun pendek (0,9) lalu mendarat dengan pantulan kecil
# (ease-out-back), skala mulai 75% dan goyangan kecil yang mereda.
REFLEKSI_BRICK_ANIM = [
    ("X.push({position:[se,ie,0],args:[k-j,B-j,h-j],yIndex:Z})",
     "X.push({position:[se,ie,0],args:[k-j,B-j,h-j],yIndex:Z,col:K,cols:L})"),
    ("totalY:P,isCollapsed:s}", "totalY:P,isCollapsed:s,col:X.col,cols:X.cols}"),
    ("isCollapsed:d}){const[__bv,__sbv]", "isCollapsed:d,col:cl=0,cols:cs=1}){const[__bv,__sbv]"),
    ("S=Math.abs(s%(f/4))*.15", "S=Math.abs(s%(f/4))*.3+cl/Math.max(1,cs-1)*.24"),
    ("if(r)if(m.current+=C,m.current>S){const T=Math.min(1,(m.current-S)*2),R=1-Math.pow(1-T,3),D=o[1]+5,P=D+(o[1]-D)*R;h.current.position.set(o[0],P,o[2]),h.current.scale.setScalar(R)}else h.current.scale.setScalar(0);else h.current.scale.setScalar(0),m.current=0",
     "if(r)if(m.current+=C,m.current>S){const T=Math.min(1,(m.current-S)/.42),u=T-1,E=1+2.2*u*u*u+1.2*u*u;"
     "h.current.position.set(o[0],o[1]+.9*(1-E),o[2]),h.current.scale.setScalar(.75+.25*Math.min(1,T*1.6)),h.current.rotation.z=(1-T)*.2*Math.sin(T*10)}"
     "else h.current.scale.setScalar(0);else h.current.scale.setScalar(0),m.current=0"),
]


def patch_refleksi_no_emulator() -> None:
    for path in glob.glob(os.path.join(PUBLIC, "refleksi", "assets", "index-D*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        n = 0
        for old, new in REFLEKSI_NO_EMULATOR + REFLEKSI_BRICK_ANIM:
            if old in js and new not in js:
                js = js.replace(old, new); n += 1
        if n:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(js)
            print(f"[3d]   refleksi: emulator WebXR dilepas / perbaikan key ({n})")
        else:
            print("[3d]   refleksi: emulator WebXR sudah dilepas" if "/*ar-no-emulator*/" in js
                  else "[3d]   refleksi: PERINGATAN impor emulator tidak ditemukan")


REFLEKSI_TEXTS = [
    ('title:"Tingkat 1: Pilar Gerbang Sektor",objectName:"Pilar Gerbang Utama"', 'title:"Tingkat 1: Tembok Gerbang Desa",objectName:"Tembok Gerbang Desa"'),
    ('text:"Pilar kiri mempunyai 4 titik pembentuk:', 'text:"Tembok kiri mempunyai 4 titik sudut:'),
    ('terhadap SUMBU-Y (x = 0) untuk mendirikan pilar cermin di sisi kanan!"', 'terhadap SUMBU-Y (x = 0) untuk membangun tembok cerminnya di sisi kanan!"'),
    ('title:"Tingkat 2: Kabin Pos Kontrol",objectName:"Kabin Pos Kontrol"', 'title:"Tingkat 2: Tembok Pos Ronda",objectName:"Tembok Pos Ronda"'),
    ('text:"Pos kontrol memiliki koordinat:', 'text:"Tembok pos ronda memiliki titik sudut:'),
    ('GARIS VERTIKAL x = 1 untuk membangun kabin cermin di sebelah kanan!"', 'GARIS VERTIKAL x = 1 untuk membangun tembok cerminnya di sebelah kanan!"'),
    ('title:"Tingkat 3: Menara Piramida Atas",objectName:"Menara Piramida Energi"', 'title:"Tingkat 3: Tembok Taman Atas",objectName:"Tembok Taman"'),
    ('text:"Menara atas memiliki koordinat:', 'text:"Tembok taman memiliki titik sudut:'),
    ('GARIS HORIZONTAL y = 3 (di atas lantai) untuk memproyeksikan dasar menara!"', 'GARIS HORIZONTAL y = 3 untuk membangun tembok cerminnya di bawah garis!"'),
    ('title:"Tingkat 4: Dek Jembatan Diagonal",objectName:"Dek Jembatan Gantung"', 'title:"Tingkat 4: Tembok Sudut Desa",objectName:"Tembok Sudut Desa"'),
    ('text:"Segmen jembatan utama memiliki titik koordinat:', 'text:"Tembok sudut desa memiliki titik sudut:'),
    ('GARIS y = x untuk menyambung jembatan silang!"', 'GARIS y = x untuk membangun tembok cerminnya!"'),
    ('title:"Tingkat 5: Reaktor Inti Sektor",objectName:"Reaktor Inti Futuristik"', 'title:"Tingkat 5: Tembok Balai Desa",objectName:"Tembok Balai Desa"'),
    ('text:"Modul reaktor utama memiliki koordinat:', 'text:"Tembok balai desa memiliki titik sudut:'),
    ('GARIS VERTIKAL x = -1 untuk melengkapi reaktor cermin di sebelah kiri!"', 'GARIS VERTIKAL x = -1 untuk membangun tembok cerminnya di sebelah kiri!"'),
    ('Nilai X dibalik tanda menjadi positif, nilai Y tetap sama.', 'Tanda nilai X dibalik, nilai Y tetap sama.'),
]


def patch_refleksi_texts() -> None:
    for path in glob.glob(os.path.join(PUBLIC, "refleksi", "assets", "index-D*.js")):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        n = 0
        for old, new in REFLEKSI_TEXTS:
            if old in js:
                js = js.replace(old, new); n += 1
        if n:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(js)
        print(f"[soal] refleksi: {n} teks soal disesuaikan dengan tembok")


# Garis kisi koordinat di semua modul dibuat kuning mencolok (kontras di atas
# rumput hijau & tanah cokelat), sumbu tetap merah/biru/hijau seperti semula.
VIVID_GRIDS = [
    ("rotasi", "assets/index-*.js",
     'sectionColor:"#3f2b19",cellColor:"#3f2b19",cellThickness:1.1,sectionThickness:1.1',
     'sectionColor:"#ffe14d",cellColor:"#ffe14d",cellThickness:1.4,sectionThickness:1.4'),
    ("dilatasi", "assets/index-*.js",
     'cellThickness:1,cellColor:"#5e4329",sectionSize:1,sectionThickness:1.5,sectionColor:"#5e4329"',
     'cellThickness:1.4,cellColor:"#ffe14d",sectionSize:1,sectionThickness:1.4,sectionColor:"#ffe14d"'),
    ("translasi", "main-*.js", "new wu(o,10,4140825,4140825)", "new wu(o,10,16769357,16769357)"),
    # angka koordinat Translasi: putih tebal bertepi hitam (dulu abu gelap), lebih besar,
    # selalu tampil di atas rumput 3D
    ("translasi", "main-*.js",
     'r.fillStyle=t,r.strokeStyle="#1f2937",r.lineWidth=10,',
     'r.fillStyle=t==="#1f2937"?"#ffffff":t,r.strokeStyle="#000000",r.lineWidth=16,'),
    ("translasi", "main-*.js",
     'r.fillStyle=t==="#1f2937"?"#ffffff":t,r.strokeStyle="#000000",r.lineWidth=16,',
     'r.fillStyle=t==="#1f2937"?"#ffe600":t,r.strokeStyle="#000000",r.lineWidth=16,'),
    ("translasi", "main-*.js",
     'let o=new fl({map:s,depthTest:!0,transparent:!0}),a=new su(o);return a.scale.set(.012,.012,1),a}',
     'let o=new fl({map:s,depthTest:!1,transparent:!0}),a=new su(o);return a.renderOrder=999,a.scale.set(.016,.016,1),a}'),
    # Koordinat: label angka (kanvas buatan sendiri, komponen eS) kuning terang
    # bertepi hitam & lebih besar agar mudah dihitung
    ("bird", "assets/index-*.js",
     'const txt=Array.isArray(a)?a.join(""):String(a??""),entry=',
     'const txt=Array.isArray(a)?a.join(""):String(a??""),num=/^[-+]?\\d+$/.test(txt.trim()),entry='),
    ("bird", "assets/index-*.js", 'ctx.strokeStyle=oCol||"#ffffff"', 'ctx.strokeStyle=num?"#000000":oCol||"#ffffff"'),
    ("bird", "assets/index-*.js", 'ctx.fillStyle=col||"#ffffff"', 'ctx.fillStyle=num?"#ffe600":col||"#ffffff"'),
    ("bird", "assets/index-*.js", 'sc=He.useMemo(()=>[i*1.15,i*1.15,1],[i])', 'sc=He.useMemo(()=>num?[i*1.7,i*1.7,1]:[i*1.15,i*1.15,1],[i,num])'),
    # Refleksi: kisi tegak bidang cermin (dulu biru pucat 22%) -> kuning tegas
    ("refleksi", "assets/index-D*.js",
     'q.jsxDEV("planeGeometry",{args:[.015,11]}',
     'q.jsxDEV("planeGeometry",{args:[.03,11]}'),
    ("refleksi", "assets/index-D*.js",
     'q.jsxDEV("planeGeometry",{args:[18,.015]}',
     'q.jsxDEV("planeGeometry",{args:[18,.03]}'),
    ("refleksi", "assets/index-D*.js",
     'color:"#d6ecff",transparent:!0,opacity:.22,depthWrite:!1',
     'color:"#ffe14d",transparent:!0,opacity:.85,depthWrite:!1'),
    # Refleksi: kisi lantai (tampak seperti ubin) dihilangkan; lantai alun-alun
    # menjadi rumput + tanah alami (ar-polyfill.js bagian 13)
    ("refleksi", "assets/index-D*.js",
     'q.jsxDEV("gridHelper",{args:[20,20,"#5b3d24","#73553a"],position:[0,.004,0]}',
     'q.jsxDEV("gridHelper",{args:[20,20,"#5b3d24","#73553a"],position:[0,.004,0],visible:!1}'),
]


def patch_vivid_grids() -> None:
    for module, pattern, old, new in VIVID_GRIDS:
        for path in glob.glob(os.path.join(PUBLIC, module, pattern)):
            with open(path, encoding="utf-8") as fh:
                js = fh.read()
            n = 0 if (old in new and new in js) else js.count(old)
            if n:
                with open(path, "w", encoding="utf-8") as fh:
                    fh.write(js.replace(old, new))
            print(f"[kisi] {os.path.relpath(path, PUBLIC)}: {old[:40]!r} x{n}")


# Pohon/hewan/semak Dilatasi berdiri tepat di permukaan bukit lantai rumput:
# medan hutan bawaan (A4) sudah diganti bidang rata + bukit dari ar-polyfill.js
DILATASI_GROUND = [
    ("function A4(c,e){const t=c-7,r=e+5,a=Math.sqrt(t*t+r*r);if(a<18)return 0;",
     "function A4(c,e){/*ar-ground-h*/if(window.__arGroundH)return window.__arGroundH(c,e,\"dilatasi\");const t=c-7,r=e+5,a=Math.sqrt(t*t+r*r);if(a<18)return 0;"),
]
# Rotasi: serigala tidak berdiri dekat rumah zona aman (rumah ~2,7 kotak lebar),
# pohon di kisi juga menjauh dari rumah
ROTASI_SPACING = [
    ("for(;d===r&&h===a||d===f[0]&&h===f[1]||d===0&&h===0;)",
     "for(;d===r&&h===a||Math.hypot(d-f[0],h-f[1])<3.2||Math.hypot(d-r,h-a)<1.5||d===0&&h===0;)"),
    ("M===0&&N===0||M===o[0]&&N===o[1]||M===f[0]&&N===f[1]||M===g[0]&&N===g[1]||b.push([M,N])",
     "M===0&&N===0||M===o[0]&&N===o[1]||Math.hypot(M-f[0],N-f[1])<2.2||Math.hypot(M-g[0],N-g[1])<1.5||b.push([M,N])"),
]


def patch_ground_spacing() -> None:
    for module, reps in (("dilatasi", DILATASI_GROUND), ("rotasi", ROTASI_SPACING)):
        for path in glob.glob(os.path.join(PUBLIC, module, "assets", "index-*.js")):
            with open(path, encoding="utf-8") as fh:
                js = fh.read()
            n = 0
            for old, new in reps:
                if old in js and new not in js:
                    js = js.replace(old, new); n += 1
            if n:
                with open(path, "w", encoding="utf-8") as fh:
                    fh.write(js)
            print(f"[3d]   {module}: tanah/jarak {n} patch")


RENDER_HOOK_RE = re.compile(r"render=function\((\w+),(\w+)\)\{if\(\2!==void 0&&\2\.isCamera!==!0\)")


def patch_render_hook() -> None:
    """Sisipkan window.__arRenderHook di awal WebGLRenderer.render setiap modul.

    Hook ini dipakai ar-polyfill.js (ARCore 6DoF) untuk menaruh kamera 3D
    sesuai pose kamera HP yang dilacak ARCore, sehingga objek menempel di
    lantai nyata.
    """
    for path in glob.glob(os.path.join(PUBLIC, "*", "**", "*.js"), recursive=True):
        with open(path, encoding="utf-8") as fh:
            js = fh.read()
        if "isCamera!==!0" not in js:
            continue

        def rep(m):
            return (f"render=function({m.group(1)},{m.group(2)}){{window.__arRenderHook&&"
                    f"window.__arRenderHook({m.group(1)},{m.group(2)},this);"
                    f"if({m.group(2)}!==void 0&&{m.group(2)}.isCamera!==!0)")

        new, n = RENDER_HOOK_RE.subn(rep, js)
        if n:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(new)
            print(f"[arcore] {os.path.relpath(path, PUBLIC)}: render hook x{n}")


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
    patch_asset_polish()
    patch_refleksi_builder()
    patch_refleksi_village()
    patch_rotasi_monkey()
    patch_rotasi_wolf()
    patch_rotasi_forest()
    patch_rotasi_cottage()
    patch_rotasi_palm()
    patch_dilatasi_forest()
    patch_dilatasi_elephant()
    patch_translasi_scene()
    patch_refleksi_wallgate()
    patch_refleksi_worker()
    patch_bird_model()
    patch_bird_nest()
    patch_render_hook()
    patch_vivid_grids()
    patch_ground_spacing()
    patch_refleksi_texts()
    patch_refleksi_no_emulator()
    patch_quiz_variety()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
