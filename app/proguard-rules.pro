# Aturan R8 untuk build rilis Transformath (isMinifyEnabled + isShrinkResources).
# Aturan bawaan: proguard-android-optimize.txt. Library androidx, Compose,
# coroutines dan ARCore juga membawa aturan konsumen sendiri; aturan di bawah
# hanya untuk hal yang tidak bisa dilihat R8 dari kode Kotlin.

# --- Jembatan JavaScript (WebView) ---------------------------------------
# Modul AR web memanggil method AndroidARBridge LEWAT NAMA dari JavaScript
# (window.AndroidBridge.recordProgress, arcoreFrame, chooseARMode, ...).
# Tanpa aturan ini R8 mengganti nama/membuangnya dan semua fitur AR,
# riwayat, serta ARCore diam-diam berhenti bekerja.
-keepattributes JavascriptInterface
-keepattributes *Annotation*
-keep class com.example.ui.screens.AndroidARBridge { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# --- ARCore ---------------------------------------------------------------
# Kode native ARCore (libarcore_sdk_*.so dan APK "Google Play Services for AR")
# memanggil kelas Java ARCore lewat JNI/refleksi.
-keep class com.google.ar.** { *; }
-keep class com.google.vr.** { *; }
-dontwarn com.google.ar.**
-dontwarn com.google.vr.**

# --- ZXing (pemindai QR di buku) -----------------------------------------
# Tidak memakai refleksi; hanya meredam peringatan kelas opsional (javax/awt).
-dontwarn com.google.zxing.**

# --- Laporan crash di Play Console ---------------------------------------
# Simpan nomor baris; unggah mapping.txt (app/build/outputs/mapping/release/)
# ke Play Console agar stack trace bisa dibaca.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
