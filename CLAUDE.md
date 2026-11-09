# Transformath — catatan kerja untuk Claude

Aplikasi Android (Jetpack Compose) untuk siswa SMP 13+ yang belajar transformasi
geometri lewat AR. **Sepenuhnya offline** (tanpa database online). Riwayat
pengerjaan disimpan di perangkat. Pengguna berbahasa Indonesia, jadi balas dan
tulis teks UI dalam Bahasa Indonesia.

## Arsitektur singkat

- **Native** (`app/src/main/java/com/example/`)
  - `ui/screens/ARScreen.kt`: layar utama. Berisi WebView persisten
    (WebViewAssetLoader, `https://appassets.androidplatform.net/assets/`) dan
    `AndroidARBridge` (JS → Kotlin): `chooseARMode`, `toggleCamera`,
    `navigateHome`, `openHelp`, `recordProgress`, `hasAppControls`, dan
    `arcore*`. Kamera berada di belakang WebView transparan.
  - `ar/ArCoreCameraView.kt` dan `ar/ArCoreState.kt`: sesi ARCore (6DoF).
    Gambar kamera digambar dengan EGL ke **TextureView**. Jangan pakai
    SurfaceView, karena Column induk punya background opak. Tiap frame menulis
    JSON `{"tr","v","p","a","aid"}`:
    - `v`: pose kamera, column-major;
    - `p`: proyeksi (near .05, far 50);
    - `a`: posisi jangkar lantai;
    - saat belum ada jangkar: `r` (titik bidik tengah layar), `rs` (0 tidak
      ada permukaan, 1 belum pasti datar, 2 bidang datar) dan `np`.
    Objek **tidak** ditaruh otomatis: siswa membidik bidang datar (lingkaran
    rebah di lantai) lalu menekan "Taruh di sini" (`arcoreRequestHit(.5,.5)`).
    Bila ARCore tidak tersedia atau gagal, `NativeARCameraPreview` (Camera2)
    dipakai bersama mode giroskop.
  - `ui/screens/ARBarcodeScannerScreen.kt`: mode "Pindai QR di Buku"
    (ZXing, setengah resolusi, QR horizontal/vertikal). Memanggil
    `__arSetMarker`.
  - `ui/components/ArModeChooserDialog.kt`: tombol Mode AR menawarkan dua
    pilihan, "AR Kamera" atau "Pindai QR". Aplikasi tidak memindai QR saat
    dibuka.
  - WebView dijeda (`onPause` + `pauseTimers`) saat aplikasi ke latar
    belakang, lewat pengamat lifecycle di `ARScreen`.
  - `data/ProgressRepository.kt` dan `ui/components/HistoryScreen.kt`:
    riwayat offline.
  - `util/OfflineFontResolver.kt`: font troika dilayani dari aset; semua
    request eksternal diblokir.
- **Modul AR web** (`app/src/main/assets/public/<modul>`): bundle *prebuilt*
  (tanpa source).

  | Folder | Nama di UI | Teknologi |
  |---|---|---|
  | `bird` | Koordinat | React + r3f |
  | `refleksi` | Refleksi | React + r3f (emulator WebXR dihapus) |
  | `rotasi` | Rotasi | React + r3f |
  | `dilatasi` | Dilatasi | React + r3f |
  | `translasi` | Translasi | Angular + three |

  Aset GLB tiap modul ada di folder modulnya.
- **File bersama** (di `public/`, disisipkan ke setiap `index.html`):
  - `ar-polyfill.js`: transparansi kamera dan mode marker (QR / AR Besar).
    Juga berisi:
    - DPR dibatasi 1,75 (bagian 0; dulu 1,0 dan tampilan pecah di HP) dan
      **kualitas adaptif** (bagian 0a, `__arPerf()`): tiap kali < 24 fps
      selama 3 dtk resolusi turun 0,25 (min. 1,0), lalu bayangan diperbarui
      tiap 6 frame;
    - fit objek ke area bebas: `FIT_CAL`, `MARKER_CAL`;
    - giroskop 3DoF (bagian 9b);
    - riwayat `__arRecord`;
    - **ARCore** (bagian 12, `ARC` dan `window.__arRenderHook`): ukuran
      diorama 1,2 m (meja) s.d. 2,4 m (manusia), tombol ⤢ (terbuka 4 dtk:
      +/−/Pindah) dan cubit;
      objek bernama `arDeco` (pohon/hewan/semak dekorasi) tidak ikut mengukur
      diorama dan yang jauh disembunyikan saat AR;
    - **lantai rumput + tanah** (bagian 13): material tanah tiap modul
      (dikenali dari warnanya, `GRASS.ground`) diberi `public/grass-floor.jpg`
      dan dicampur `public/earth-floor.jpg` lewat `onBeforeCompile` (derau fbm
      berbasis posisi dunia, jadi bercak tanah tidak berulang; tanah ±50%,
      ambang tegas `smoothstep(0.478, 0.502)` + tepi tanah lebih gelap). Ubin =
      1/8 lebar tanah terkecil, kecuali `GRASS.tile` (Dilatasi 3,2). Tekstur
      HD 1024 px dibakar ulang dengan `tools/floor/bake_floor.py`.
      **Perbukitan**: di luar area papan (`GRASS.flat`: otomatis 0,75 × lebar
      papan; manual untuk Koordinat, Dilatasi, Refleksi) bidang tanah dibagi
      96×96 dan dinaikkan di vertex shader; normal dari kemiringan. Semua
      dihitung di ruang lokal grup papan (`uArRoot`, diperbarui tiap frame)
      agar pola & bukit tidak bergeser saat modul me-zoom grupnya.
  - `ar-ui.js`: header seragam `#ar-head`, pop-up `.ar-pop`, panel
    `.ar-panel`, dan penyembunyian tombol duplikat (`data-ar-hide`).
  - `ar-theme.css`: satu tema warna untuk semua modul.

## Aturan penting: bundle dipatch lewat skrip

Semua perubahan pada bundle JS/CSS/HTML modul dilakukan lewat
**`tools/ar-theme/apply_ar_theme.py`**, yang mengganti string secara
idempoten. Langkahnya:

1. Tambahkan patch (pasangan `old → new`, atau `_replace_method` untuk method
   Angular) di skrip, lalu daftarkan di `main()`.
2. Jalankan `python3 tools/ar-theme/apply_ar_theme.py` **dua kali**. Run kedua
   harus melaporkan "sudah …" atau 0 perubahan (idempoten).
3. Jalankan `node --check` pada bundle yang berubah.

Jangan mengedit bundle langsung tanpa memasukkannya ke skrip, karena perubahan
bisa hilang. Patch berbasis pasangan `old → new` mengandaikan bundle yang
belum dipatch: bila mengubah teks `new` patch lama, tambahkan pasangan
pengubah (versi lama → versi baru) **sebelum** entri itu, atau pulihkan
bundle dari riwayat git lalu jalankan skrip ulang. Bundle juga build
*development* React (`jsxDEV`): jangan menambah elemen array tanpa `key`. Hindari patch yang `new`-nya mengandung `old` (akan dobel saat
dijalankan ulang).

### Nama hasil minify (untuk menulis patch)

| Modul | Nama |
|---|---|
| refleksi | GLTFLoader `FF`, React `ue`, JSX `q.jsxDEV`, useFrame `Gi` |
| rotasi | GLTFLoader `W7`, React `ke`, JSX `te.jsxDEV`, useFrame `Xh`; pohon `qj`, papan `Jj`, monyet `Yj`, predator `Zj` |
| dilatasi | GLTFLoader `Q3`, React `qe`, JSX `O.jsxDEV`, useFrame `ud`; gajah `vL` |
| translasi | GLTFLoader `dm`, Group `Yt`, Mesh `re`, MeshStandardMaterial `Ke`, MeshBasicMaterial `En` |
| bird | React `He`, useFrame `MA`, JSX `K.jsxDEV`; burung `pj`; sumbu `fj` |

Catatan per modul:
- **translasi**: helper GLB yang dipakai bersama adalah `window.__arGlb(dm, url)`.
- **bird**: tidak punya GLTFLoader, jadi parser GLB dibuat sendiri
  (`__arParseGLB`).

## Model 3D

- Unggahan pengguna (Meshy, dll.) selalu **dikompres**:
  - `tools/mesh-optimizer/decimate_tex.py SRC OUT TARGET_TRIS` memakai
    pymeshlab (quadric dengan tekstur) dan JPEG 1024. Pasangannya
    `glb_load.py`. Dependensi: `pip install pymeshlab` dan apt
    `libopengl0 libglu1-mesa`.
  - Untuk palem: `palm_split.py`.
  - Model yang detailnya berupa geometri (mis. tembok bata Refleksi) **jangan**
    di-decimate, karena batanya pecah. Panggang tampilannya ke balok
    bertekstur: render 5 sisi dengan `tools/mesh-optimizer/bake_views.html`,
    lalu jalankan `bake_box_wall.py DIR OUT.glb W H D` dengan ukuran sama
    seperti model lama.
- Skala relatif antar-aset: hewan/manusia sekitar 1 satuan, rumah sekitar 2×,
  palem sekitar 1,5× rumah, semak setinggi lutut. Kisi koordinat semua modul
  berwarna kuning `#ffe14d` (`VIVID_GRIDS`; di Koordinat ada garis tiap 5
  satuan berwarna jingga).
- Rig dan animasi buatan sendiri ada di `tools/wolf-rig` (serigala berlari),
  `tools/rig/bird_rig.py` (kepak sayap), `tools/rig/human_rig.py`
  (supervisor) dan `tools/rig/elephant_rig.py` (gajah: kepala, telinga,
  4 ruas belalai; masukannya Elephant.glb tanpa rig dari riwayat git).
- Tembok desa Refleksi: segmen ±3,2 saling bertumpuk 13% (`seg/1,6`),
  diperpanjang 0,3 di tiap ujung agar rapat. Animasi bata: dipasang satu per
  satu kiri→kanan, baris dari bawah, turun 0,9 dengan pantulan kecil.
- Aset bersama di `rotasi/`: `Palm.glb` (kelapa, 10 ribu segitiga via
  `tools/mesh-optimizer/palm_lite.py`), `Cottage.glb` (12 ribu), `Bush.glb` (semak, dipakai
  di kelima modul), `Monkey.glb`, `Wolf.glb`, `Cottage.glb`. `bird/Nest.glb`
  = pohon bersarang (sarang di (0,30; 0,9; 0,07) model) untuk sasaran &
  pengecoh di Koordinat. Model ber-rig yang dipakai berulang dikloning dengan
  `__arSkClone` (kerangka sendiri).
- Anggaran kasar per frame di HP:
  - terukur (renderer.info): Koordinat ±165 ribu, Rotasi ±160 ribu,
    Translasi ±195 ribu, Dilatasi ±210 ribu, Refleksi ±430 ribu (terberat;
    17 segmen tembok desa 16 ribu + 144 bata = 144 draw call).
  - Satu model sebaiknya ≤ 10 ribu segitiga. Refleksi: WallLow.glb 16 ribu
    (asli; tembok desa), Wall.glb tidak dirender, Brick.glb 300.
  - **Jangan** `KEEP_BORDER=0` untuk model tembok/batu: jahitan UV robek dan
    permukaan jadi pecahan segitiga (pernah terjadi pada WallLow). Selalu
    periksa hasil penyederhanaan dari dekat, bukan hanya dari jauh.

## Build rilis (R8)

`isMinifyEnabled` dan `isShrinkResources` aktif untuk rilis. Aturan di
`app/proguard-rules.pro`: `AndroidARBridge` dan semua method
`@JavascriptInterface` **wajib** dipertahankan (dipanggil lewat nama dari JS);
ARCore (`com.google.ar.**`) dipertahankan untuk JNI. Bila menambah jembatan JS
baru atau library yang memakai refleksi, tambahkan aturannya. Setelah build
rilis, unggah `mapping.txt` ke Play Console.

## Pengujian (tanpa Android SDK di sandbox)

Kotlin **tidak bisa dikompilasi** di sandbox (tidak ada Android SDK). Bagian
web diuji dengan Playwright (Chromium swiftshader). Sajikan aset dulu:

```bash
cd app/src/main/assets && python3 -m http.server 8765
```

Lalu jalankan:
- `node tools/testing/ar_modes_test.js translasi bird`: kamera dan giroskop,
  ketuk-2x titik lantai, mode QR, AR Besar, kamera mati.
- `OUT=/tmp/ar-shots node tools/testing/arcore_test.js translasi`: jembatan
  ARCore palsu dengan kamera mengorbit. Objek harus tetap di tempat dan
  sisinya terlihat. Tangkapan layar disimpan di `$OUT`.

Font troika harus di-*route* ke `public/fonts/unicode-font-resolver`. Kalau
tidak, adegan gagal render. Skrip uji sudah melakukannya.

Data font sudah dipangkas oleh `tools/fonts/trim_font_resolver.py` (6,3 MB →
±1,2 MB): hanya latin, latin-ext, greek, math, symbols, symbols-2 dengan
sans-serif normal 100/400/700 dan italic 400/700. Yang benar-benar dipakai
modul saat ini hanya `latin`. Bila teks 3D baru butuh aksara/bobot lain,
ubah `KEEP_FONTS`/`KEEP_FORMS` lalu ambil ulang datanya dari
unicode-font-resolver v1.0.1.

## Logika soal (sudah dicek benar)

- **Translasi**: a = x′ − x, b = y′ − y. Soal pertama ikut diacak.
- **Refleksi**: lima level (sumbu-Y; x = 1; y = 3; y = x; x = −1). Teks
  menyebut "tembok". Koordinat tiap level digeser acak saat modul dibuka
  (`__arReflVary`; kunci jawaban & teks dihitung ulang, jarak ke cermin ≥ 1,
  |x| ≤ 9, 0 ≤ y ≤ 8).
- **Rotasi**: berlawanan jarum jam; sudut tidak sama dua soal berturut-turut. 90° memetakan (x, y) → (−y, x), 180°
  memetakan → (−x, −y), dan 270° memetakan → (y, −x).
- **Dilatasi**: A′ = k·A dengan pusat (0, 0). Pusat gajah 1–4, k 2/3
  (32 soal), tidak mengulang soal sebelumnya.
- **Koordinat**: y di layar adalah −z di adegan; toleransi 0,4. Sasaran =
  sarang di pohon; pohon pengecoh identik (`fakePeaks`, min. 2, jarak ≥ 2,5);
  burung mendarat di ketinggian sarang (`ay`, radius 0,6).

## Alur git

- Kerjakan di branch yang ditentukan sesi.
- Bila pengguna berkata "merge dulu", buat PR lalu merge. Setelah merge,
  pastikan commit terakhir ada di `main` dengan
  `git merge-base --is-ancestor`.
- Setelah merge, mulai pekerjaan baru dari `origin/main`.

## Kebijakan privasi

- Sumber utama: `app/src/main/assets/public/privacy-policy.html`.
  `privacy_policy.html` harus identik dengannya.
- Ringkasan native ada di `ui/components/PrivacyPolicyDialog.kt`; nomor versi
  harus sama dengan halaman HTML.
- `docs/index.html` dan `docs/privacy-policy.html` adalah salinan untuk GitHub
  Pages. Setiap kali kebijakan berubah, salin ulang ke `docs/`.
- Kebijakan wajib menyebut ARCore (Google Play Services for AR) dan Kebijakan
  Privasi Google.

## Rumput 3D, tinggi tanah & tulisan (ar-polyfill.js)

- **Rumput 3D tambahan** (`arBuildBlades`, sedikit saja; rumput utama tetap
  tekstur lantai): 3 helai tipis melengkung per rumpun (3 segitiga/helai),
  digabung jadi satu mesh anak `GRASS.ref`, maks. 2.500 rumpun (Refleksi 700). Hanya tumbuh di bagian rumput
  (topeng tanah dihitung di GPU dengan derau yang sama dengan lantai), menjauhi
  garis kisi (pita 0,2 kotak), mengikuti bukit, bergoyang (`uArTime`).
  Konfigurasi per modul di `BLADES.cfg` (jarak kisi, pusat, setengah lebar
  kisi, radius). Disembunyikan saat lantai disembunyikan atau saat ARCore aktif.
- **Hash derau tanpa `sin()`** (`arH`) sehingga JS `window.__arGroundH(x, z, mod)`
  memberi tinggi bukit yang identik dengan shader. Dipakai agar pohon/hewan
  berdiri di permukaan bukit (Dilatasi: `A4`; Rotasi: pohon `qj` & semak).
- **Tulisan mencolok** (`arTextPop`): semua angka koordinat (teks troika)
  kuning `#ffe600`, tebal, tepi hitam, 1,35× lebih besar, selalu di atas rumput.
  Koordinat memakai label kanvas sendiri (`eS`) dan Translasi memakai sprite
  (`createTextSprite`); keduanya dipatch lewat `VIVID_GRIDS`.
- Gajah asli & bayangan Dilatasi memakai jam animasi yang sama
  (`mixer.setTime(clock.elapsedTime % durasi)`), jadi geraknya serempak.
- Koordinat: angka sasaran tidak ditulis di panel (siswa memperkirakan dari
  tanda sarang); hanya "Posisi" yang tampil (CSS di `ar-theme.css`).
- **Alas tanah AR seragam** (`ARFLOOR`, `arBuildARFloor`): saat kamera AR aktif,
  tanah bawaan modul disembunyikan dan diganti satu bidang rumput+tanah
  tembus pandang 50% (`uArAlpha`) yang memudar melingkar (`uArFadeR`), datar,
  bernama `arFloorAR` (tidak ikut mengukur diorama ARCore).
