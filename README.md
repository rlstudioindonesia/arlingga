# Transformath AR

Aplikasi Android untuk belajar **transformasi geometri** dengan *Augmented
Reality* (AR), untuk siswa **SMP usia 13 tahun ke atas**. Aplikasi dipakai
dengan pendampingan guru dan orang tua.

Aplikasi **berjalan sepenuhnya offline**: tanpa akun, tanpa database online,
dan tanpa iklan. Riwayat pengerjaan hanya disimpan di HP siswa.

## Modul

| Modul | Misi | Materi |
|---|---|---|
| **Koordinat** | Sarang Burung Bubu: terbangkan burung ke titik (x, y) | Bidang Kartesius |
| **Translasi** | Evakuasi Gempa: geser anak ayam ke tempat aman | T(a, b): a = x′ − x, b = y′ − y |
| **Refleksi** | Gerbang Desa: bangun tembok cermin | Sumbu-Y, garis x = h, y = k, y = x |
| **Rotasi** | Jungle Rescue: putar monyet ke zona aman | 90°, 180°, 270° berlawanan jarum jam |
| **Dilatasi** | Gajah Sumatra: perbesar gajah dengan faktor k | P′(kx, ky), pusat (0, 0) |

Setiap modul punya soal bertingkat, umpan balik langsung, dan riwayat nilai
per percobaan (menu **Riwayat**).

## Mode AR

Tekan tombol **Mode AR** di header modul, lalu pilih salah satu mode berikut.

1. **AR Kamera**
   - **Dengan ARCore** (HP yang mendukung *Google Play Services for AR*):
     - Objek ditaruh otomatis di lantai atau meja yang terdeteksi.
     - Objek benar-benar **menempel di lantai**: siswa bisa berjalan
       mengelilinginya dan melihat dari samping atau dari dekat.
     - **Ketuk 2x** di layar untuk memindahkan objek ke titik lantai lain.
   - **Tanpa ARCore**: objek tampil di atas kamera dan distabilkan dengan
     giroskop. Ketuk 2x untuk menaruh objek di titik lantai.
2. **Pindai QR di Buku**
   - Arahkan kamera ke QR modul di buku. Objek muncul tepat di atas QR,
     dengan ukuran mengikuti QR.
   - QR bisa dibaca dalam posisi HP tegak maupun mendatar.
   - Pilihan **AR Besar** menampilkan objek lebih besar di titik lantai.

## Kebutuhan

- Android 7.0 (API 24) atau lebih baru, dengan kamera.
- ARCore bersifat opsional. Daftar HP yang didukung:
  <https://developers.google.com/ar/devices>

## Membangun aplikasi

Buka folder proyek di **Android Studio** (Ladybug atau lebih baru), tunggu
*Gradle sync* selesai, lalu pilih **Run ▶** atau **Build → Build APK(s)**.
APK akan berada di `app/build/outputs/apk/debug/`.

## Struktur proyek

```
app/src/main/java/com/example/
  ui/screens/ARScreen.kt          layar utama, WebView modul, jembatan JS ↔ Android
  ar/                             ARCore: kamera + pelacakan lantai (6DoF)
  ui/screens/ARBarcodeScannerScreen.kt   pemindai QR buku
  data/ProgressRepository.kt      riwayat pengerjaan (offline)
app/src/main/assets/public/
  bird/ translasi/ refleksi/ rotasi/ dilatasi/   modul AR (web 3D) + model GLB
  ar-polyfill.js ar-ui.js ar-theme.css           kamera AR, tampilan seragam, tema
tools/
  ar-theme/apply_ar_theme.py      skrip patch modul web (idempoten)
  mesh-optimizer/ rig/ wolf-rig/  kompresi model 3D & animasi
  testing/                        uji otomatis fitur AR (Playwright)
```

Catatan teknis lengkap untuk pengembang ada di [`CLAUDE.md`](CLAUDE.md).

## Pengujian fitur AR (tanpa HP)

Sajikan aset modul:

```bash
cd app/src/main/assets && python3 -m http.server 8765
```

Di terminal lain, uji kamera AR, giroskop, titik lantai, QR dan AR Besar
dengan profil HP Android:

```bash
PHONE=1 node tools/testing/ar_modes_test.js translasi bird refleksi rotasi dilatasi
```

Uji ARCore memakai simulasi pose kamera:

```bash
PHONE=1 node tools/testing/arcore_test.js translasi
```

## Privasi

Kebijakan privasi tersedia di dalam aplikasi (menu Beranda) dan di
`app/src/main/assets/public/privacy-policy.html`. Ringkasnya:

- Kamera hanya dipakai untuk AR dan pemindaian QR. Gambar tidak disimpan
  atau dikirim ke mana pun.
- Aplikasi tidak mengumpulkan data pribadi.
- Riwayat nilai tersimpan lokal dan bisa dihapus dari aplikasi.

### Kebijakan privasi online (GitHub Pages)

Salinan kebijakan privasi untuk ditautkan di Google Play ada di folder
[`docs/`](docs/). Untuk mengonlinekannya, buka **Settings → Pages** lalu atur
**Source: Deploy from a branch**, **Branch: `main`**, folder **`/docs`**.
Alamatnya menjadi `https://<pemilik>.github.io/<repo>/`.

Untuk repo private, GitHub Pages membutuhkan paket GitHub Pro/Team. Tanpa paket
itu, buat repo **public** terpisah yang hanya berisi isi folder `docs/`.
Setiap kali kebijakan diubah, salin juga
`app/src/main/assets/public/privacy-policy.html` ke `docs/index.html` dan
`docs/privacy-policy.html`.
