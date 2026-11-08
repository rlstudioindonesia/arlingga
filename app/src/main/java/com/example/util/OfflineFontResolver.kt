package com.example.util

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse

/**
 * Melayani data font `unicode-font-resolver` (dipakai troika-three-text untuk
 * teks 3D di modul Refleksi, Rotasi, dan Dilatasi) dari aset aplikasi.
 *
 * Tanpa ini, teks 3D mengunduh font dari cdn.jsdelivr.net. Jika perangkat offline
 * atau CDN diblokir jaringan sekolah, pemuatan font gagal dan SELURUH scene 3D
 * tidak dirender (objek AR tidak muncul). Karena aplikasi offline, file yang
 * tidak ikut dibundel tidak diunduh (lihat [blockExternal]).
 */
object OfflineFontResolver {
  private const val CDN_HOST = "cdn.jsdelivr.net"
  private const val CDN_PREFIX = "/gh/lojjic/unicode-font-resolver@v1.0.1/packages/data/"
  private const val ASSET_DIR = "public/fonts/unicode-font-resolver/"

  private val HEADERS = mapOf(
    "Access-Control-Allow-Origin" to "*",
    "Cache-Control" to "max-age=31536000"
  )

  /** Mengubah URL CDN menjadi path aset lokal, atau null jika bukan URL font resolver. */
  fun assetPathFor(uri: Uri?): String? {
    if (uri == null || uri.host != CDN_HOST) return null
    val path = uri.path ?: return null
    if (!path.startsWith(CDN_PREFIX)) return null
    val relative = path.removePrefix(CDN_PREFIX)
    if (relative.isEmpty() || relative.contains("..")) return null
    return ASSET_DIR + relative
  }

  fun intercept(context: Context, uri: Uri?): WebResourceResponse? {
    val assetPath = assetPathFor(uri) ?: return null
    val stream = runCatching { context.assets.open(assetPath) }.getOrNull() ?: return null
    val mime = when {
      assetPath.endsWith(".json") -> "application/json"
      assetPath.endsWith(".woff2") -> "font/woff2"
      assetPath.endsWith(".woff") -> "font/woff"
      else -> "application/octet-stream"
    }
    return WebResourceResponse(mime, if (mime == "application/json") "UTF-8" else null, 200, "OK", HEADERS, stream)
  }

  /**
   * Aplikasi berjalan 100% OFFLINE: setiap permintaan ke host di luar aset
   * aplikasi (mis. Firebase, CDN, Google Fonts) dijawab kosong secara lokal
   * sehingga tidak ada data yang keluar dari perangkat.
   */
  fun blockExternal(uri: Uri?): WebResourceResponse? {
    if (uri == null) return null
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "http" && scheme != "https") return null
    if (uri.host == APP_ASSET_HOST) return null
    return WebResourceResponse(
      "text/plain",
      "UTF-8",
      404,
      "Offline",
      HEADERS,
      java.io.ByteArrayInputStream(ByteArray(0))
    )
  }

  private const val APP_ASSET_HOST = "appassets.androidplatform.net"
}
