package com.example.util

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.InvertedLuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class ScannedBarcodeResult(
  val rawText: String,
  val format: String,
  val normalizedCenterX: Float = 0.5f,
  val normalizedCenterY: Float = 0.45f,
  val normalizedScale: Float = 1.0f,
  /** Lebar QR di layar sebagai pecahan lebar frame (0..1); 0 = tidak diketahui. */
  val normalizedWidth: Float = 0f,
  val timestamp: Long = System.currentTimeMillis()
)

object BarcodeDecoder {
  private const val MAX_DECODE_DIMENSION = 1024

  private val hints = mapOf(
    DecodeHintType.POSSIBLE_FORMATS to listOf(
      BarcodeFormat.QR_CODE,
      BarcodeFormat.CODE_128,
      BarcodeFormat.CODE_39,
      BarcodeFormat.CODE_93,
      BarcodeFormat.EAN_13,
      BarcodeFormat.EAN_8,
      BarcodeFormat.UPC_A,
      BarcodeFormat.UPC_E,
      BarcodeFormat.DATA_MATRIX,
      BarcodeFormat.PDF_417,
      BarcodeFormat.AZTEC
    ),
    DecodeHintType.TRY_HARDER to true,
    DecodeHintType.CHARACTER_SET to "UTF-8"
  )

  /**
   * Thread-safe barcode/QR decoder with automatic downsampling for large gallery images,
   * center-crop fallback, and QR marker position/scale extraction for AR anchoring.
   */
  @Synchronized
  fun decode(bitmap: Bitmap): ScannedBarcodeResult? {
    val reader = MultiFormatReader().apply { setHints(hints) }
    return try {
      val workingBitmap = downsampleIfNeeded(bitmap)
      val width = workingBitmap.width
      val height = workingBitmap.height
      if (width <= 0 || height <= 0) return null

      // 1. Try full frame first
      decodeBitmapRegion(
        reader = reader,
        bitmap = workingBitmap,
        left = 0,
        top = 0,
        width = width,
        height = height,
        fullWidth = width,
        fullHeight = height
      )?.let { return it }

      // 2. Fallback: try center viewfinder region (65% of frame) to isolate QR code from background clutter
      if (width >= 120 && height >= 120) {
        val cropW = (width * 0.65f).toInt().coerceAtLeast(60)
        val cropH = (height * 0.65f).toInt().coerceAtLeast(60)
        val left = (width - cropW) / 2
        val top = (height - cropH) / 2
        decodeBitmapRegion(
          reader = reader,
          bitmap = workingBitmap,
          left = left,
          top = top,
          width = cropW,
          height = cropH,
          fullWidth = width,
          fullHeight = height
        )?.let { return it }
      }

      null
    } catch (_: Exception) {
      null
    } finally {
      reader.reset()
    }
  }

  private fun decodeBitmapRegion(
    reader: MultiFormatReader,
    bitmap: Bitmap,
    left: Int,
    top: Int,
    width: Int,
    height: Int,
    fullWidth: Int,
    fullHeight: Int
  ): ScannedBarcodeResult? {
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, left, top, width, height)
    val source = RGBLuminanceSource(width, height, pixels)

    val result = runCatching {
      reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
    }.recoverCatching {
      reader.reset()
      reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source)))
    }.recoverCatching {
      reader.reset()
      reader.decodeWithState(BinaryBitmap(HybridBinarizer(InvertedLuminanceSource(source))))
    }.getOrNull() ?: return null

    val text = result.text?.trim().orEmpty()
    if (text.isEmpty()) return null

    // Compute normalized QR center, apparent scale and on-screen width from ZXing ResultPoints
    val validPoints = result.resultPoints?.filterNotNull().orEmpty()
    var normX = 0.5f
    var normY = 0.45f
    var normScale = 1.0f
    var normWidth = 0f

    if (validPoints.isNotEmpty() && fullWidth > 0 && fullHeight > 0) {
      // Untuk QR, 3 titik pertama adalah pusat finder pattern
      // [kiri-bawah, kiri-atas, kanan-atas]; pusat QR = tengah diagonal kiri-bawah/kanan-atas.
      val (cx, cy) = if (result.barcodeFormat == BarcodeFormat.QR_CODE && validPoints.size >= 3) {
        val bl = validPoints[0]
        val tr = validPoints[2]
        ((bl.x + tr.x) / 2f + left) to ((bl.y + tr.y) / 2f + top)
      } else {
        (validPoints.map { it.x + left }.average().toFloat()) to
          (validPoints.map { it.y + top }.average().toFloat())
      }
      normX = (cx / fullWidth.toFloat()).coerceIn(0.03f, 0.97f)
      normY = (cy / fullHeight.toFloat()).coerceIn(0.03f, 0.97f)

      var widthPx = 0f
      if (result.barcodeFormat == BarcodeFormat.QR_CODE && validPoints.size >= 3) {
        val bl = validPoints[0]
        val tl = validPoints[1]
        val tr = validPoints[2]
        val side = (hypot(tl.x - tr.x, tl.y - tr.y) + hypot(tl.x - bl.x, tl.y - bl.y)) / 2f
        // Jarak antar pusat finder = (N - 7) modul; lebar QR = N modul.
        // Untuk QR URL pendek (versi 2–4, N = 25–33) rasionya ~1.36.
        widthPx = side * 1.36f
      } else if (validPoints.size >= 2) {
        var maxSpan = 0f
        for (i in validPoints.indices) {
          for (j in i + 1 until validPoints.size) {
            val dist = hypot(validPoints[i].x - validPoints[j].x, validPoints[i].y - validPoints[j].y)
            if (dist > maxSpan) maxSpan = dist
          }
        }
        widthPx = maxSpan
      }

      if (widthPx > 0f) {
        normWidth = (widthPx / fullWidth.toFloat()).coerceIn(0.05f, 1.0f)
        val minDim = min(fullWidth, fullHeight).toFloat().coerceAtLeast(1f)
        // Skala relatif lama (dipertahankan untuk kompatibilitas)
        normScale = (widthPx / (minDim * 0.45f)).coerceIn(0.65f, 1.55f)
      }
    }

    return ScannedBarcodeResult(
      rawText = text,
      format = result.barcodeFormat?.name ?: "BARCODE",
      normalizedCenterX = normX,
      normalizedCenterY = normY,
      normalizedScale = normScale,
      normalizedWidth = normWidth
    )
  }

  private fun downsampleIfNeeded(bitmap: Bitmap): Bitmap {
    val maxSide = max(bitmap.width, bitmap.height)
    if (maxSide <= MAX_DECODE_DIMENSION) return bitmap
    val scale = MAX_DECODE_DIMENSION.toFloat() / maxSide.toFloat()
    val targetWidth = (bitmap.width * scale).toInt().coerceAtLeast(1)
    val targetHeight = (bitmap.height * scale).toInt().coerceAtLeast(1)
    return runCatching {
      Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }.getOrDefault(bitmap)
  }
}
