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

    // Compute normalized QR center and apparent scale from ZXing ResultPoints
    val validPoints = result.resultPoints?.filterNotNull().orEmpty()
    var normX = 0.5f
    var normY = 0.45f
    var normScale = 1.0f

    if (validPoints.isNotEmpty() && fullWidth > 0 && fullHeight > 0) {
      val avgX = validPoints.map { it.x + left }.average().toFloat()
      val avgY = validPoints.map { it.y + top }.average().toFloat()
      normX = (avgX / fullWidth.toFloat()).coerceIn(0.15f, 0.85f)
      normY = (avgY / fullHeight.toFloat()).coerceIn(0.20f, 0.78f)

      if (validPoints.size >= 2) {
        var maxSpan = 0f
        for (i in validPoints.indices) {
          for (j in i + 1 until validPoints.size) {
            val dx = validPoints[i].x - validPoints[j].x
            val dy = validPoints[i].y - validPoints[j].y
            val dist = hypot(dx, dy)
            if (dist > maxSpan) maxSpan = dist
          }
        }
        val minDim = min(fullWidth, fullHeight).toFloat().coerceAtLeast(1f)
        // Typical QR code span in viewfinder is ~0.32 of minDim
        val ratio = (maxSpan / (minDim * 0.32f)).coerceIn(0.65f, 1.55f)
        normScale = ratio
      }
    }

    return ScannedBarcodeResult(
      rawText = text,
      format = result.barcodeFormat?.name ?: "BARCODE",
      normalizedCenterX = normX,
      normalizedCenterY = normY,
      normalizedScale = normScale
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
