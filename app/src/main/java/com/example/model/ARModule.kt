package com.example.model

enum class ARModule(
  val id: String,
  val title: String,
  val subtitle: String,
  val path: String,
  val icon: String,
  val accentColorHex: Long = 0xFF38BDF8,
  val sampleBarcodePayload: String = ""
) {
  HUB(
    id = "hub",
    title = "Beranda AR",
    subtitle = "Pusat Modul AR",
    path = "public/index.html",
    icon = "🚀",
    accentColorHex = 0xFF6366F1
  ),
  BARCODE(
    id = "barcode",
    title = "Mode AR Barcode",
    subtitle = "Munculkan 3D dari Barcode",
    path = "barcode",
    icon = "📷",
    accentColorHex = 0xFFFFB300
  ),
  KOORDINAT(
    id = "bird",
    title = "Koordinat AR",
    subtitle = "Sarang Burung Bubu",
    path = "public/bird/index.html",
    icon = "🦅",
    accentColorHex = 0xFFFF6B6B,
    sampleBarcodePayload = "https://q.me-qr.com/vddptx5z"
  ),
  REFLEKSI(
    id = "refleksi",
    title = "Refleksi AR",
    subtitle = "Gerbang Cermin Spasial",
    path = "public/refleksi/index.html",
    icon = "🪞",
    accentColorHex = 0xFF06B6D4,
    sampleBarcodePayload = "https://q.me-qr.com/duq2p78r"
  ),
  TRANSLASI(
    id = "translasi",
    title = "Translasi AR",
    subtitle = "Misi Evakuasi Gempa",
    path = "public/translasi/index.html",
    icon = "🌍",
    accentColorHex = 0xFF10B981,
    sampleBarcodePayload = "https://q.me-qr.com/009xctrp"
  ),
  ROTASI(
    id = "rotasi",
    title = "Rotasi AR",
    subtitle = "Jungle Rescue (90°, 180°, 270°)",
    path = "public/rotasi/index.html",
    icon = "🔄",
    accentColorHex = 0xFFF59E0B,
    sampleBarcodePayload = "https://q.me-qr.com/woxy6ce8"
  ),
  DILATASI(
    id = "dilatasi",
    title = "Dilatasi AR",
    subtitle = "Transformasi Skala Gajah",
    path = "public/dilatasi/index.html",
    icon = "🐘",
    accentColorHex = 0xFF00F0FF,
    sampleBarcodePayload = "https://q.me-qr.com/1cub3u0s"
  );

  val isWebXRModule: Boolean
    get() = this != HUB && this != BARCODE

  companion object {
    val interactiveModules: List<ARModule>
      get() = listOf(KOORDINAT, REFLEKSI, TRANSLASI, ROTASI, DILATASI)

    fun fromUrl(url: String?): ARModule? {
      if (url.isNullOrBlank()) return null
      return when {
        url.contains("/bird/") -> KOORDINAT
        url.contains("/refleksi/") -> REFLEKSI
        url.contains("/translasi/") -> TRANSLASI
        url.contains("/rotasi/") -> ROTASI
        url.contains("/dilatasi/") -> DILATASI
        url.contains("/public/index.html") || url.endsWith("/public/") -> HUB
        else -> null
      }
    }

    fun fromBarcodeText(text: String?): ARModule? {
      if (text.isNullOrBlank()) return null
      val lower = text.trim().lowercase()
      return when {
        lower.contains("vddptx5z") || lower.contains("koordinat") ||
          lower.contains("bird") || lower.contains("bubu") ||
          lower.contains("titik") || lower.contains("xyz") -> KOORDINAT
        lower.contains("009xctrp") || lower.contains("translasi") ||
          lower.contains("gempa") || lower.contains("geser") ||
          lower.contains("vektor") -> TRANSLASI
        lower.contains("duq2p78r") || lower.contains("refleksi") ||
          lower.contains("cermin") || lower.contains("mirror") -> REFLEKSI
        lower.contains("woxy6ce8") || lower.contains("rotasi") ||
          lower.contains("putar") || lower.contains("sudut") ||
          lower.contains("jungle") -> ROTASI
        lower.contains("1cub3u0s") || lower.contains("dilatasi") ||
          lower.contains("skala") || lower.contains("faktor") ||
          lower.contains("gajah") -> DILATASI
        else -> null
      }
    }
  }
}
