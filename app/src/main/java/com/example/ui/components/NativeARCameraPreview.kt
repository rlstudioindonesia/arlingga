package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import kotlin.math.min
import kotlin.math.max
import android.util.Size
import android.graphics.RectF
import android.graphics.Matrix
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Renders the live camera feed directly via Android's native Camera2 API + TextureView
 * behind the transparent WebView. This avoids Chromium's WebView VideoCaptureCamera2
 * and prevents GPU SharedImage mailbox errors inside WebView video elements.
 */
@SuppressLint("MissingPermission")
@Composable
fun NativeARCameraPreview(
  modifier: Modifier = Modifier,
  isFlashlightOn: Boolean = false,
  onTextureViewCreated: ((TextureView) -> Unit)? = null
) {
  var isStreamReady by remember { mutableStateOf(false) }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          colors = listOf(
            Color(0xFF06204F),
            Color(0xFF0F2350),
            Color(0xFF06204F)
          )
        )
      )
  ) {
    // Subtle spatial AR grid backdrop shown while camera initializes or if emulator has no physical camera
    Canvas(modifier = Modifier.fillMaxSize()) {
      val step = 48.dp.toPx()
      val gridColor = Color(0xFF42AFFF).copy(alpha = if (isStreamReady) 0.04f else 0.12f)
      var x = 0f
      while (x < size.width) {
        drawLine(
          color = gridColor,
          start = Offset(x, 0f),
          end = Offset(x, size.height),
          strokeWidth = 1f
        )
        x += step
      }
      var y = 0f
      while (y < size.height) {
        drawLine(
          color = gridColor,
          start = Offset(0f, y),
          end = Offset(size.width, y),
          strokeWidth = 1f
        )
        y += step
      }
    }

    val controller = remember { NativeCamera2Controller { ready -> isStreamReady = ready } }

    DisposableEffect(controller) {
      onDispose {
        controller.stop()
      }
    }

    LaunchedEffect(isFlashlightOn) {
      controller.setTorch(isFlashlightOn)
    }

    AndroidView(
      modifier = Modifier.fillMaxSize(),
      factory = { ctx ->
        TextureView(ctx).apply {
          layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
          )
          isOpaque = false
          onTextureViewCreated?.invoke(this)
          surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
              controller.start(ctx, surface, width, height)
              applyCameraTransform(this@apply, controller.previewSize)
              onTextureViewCreated?.invoke(this@apply)
            }

            // Dipanggil saat HP diputar (vertikal <-> horizontal): perbarui rotasi & crop
            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
              applyCameraTransform(this@apply, controller.previewSize)
            }

            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
              controller.stop()
              return true
            }

            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
              if (!isStreamReady) {
                isStreamReady = true
              }
            }
          }
        }
      },
      update = { view -> applyCameraTransform(view, controller.previewSize) }
    )
  }
}

/**
 * Menyesuaikan pratinjau kamera dengan orientasi layar (vertikal maupun horizontal)
 * dan memotong tengah (center-crop) agar gambar tidak gepeng. Posisi & ukuran QR
 * yang dideteksi dari [TextureView.getBitmap] pun sama dengan yang dilihat siswa,
 * sehingga objek 3D tepat berada di atas QR pada buku dalam kedua orientasi.
 */
private fun applyCameraTransform(view: TextureView, previewSize: Size?) {
  val viewW = view.width.toFloat()
  val viewH = view.height.toFloat()
  if (previewSize == null || viewW <= 0f || viewH <= 0f) return
  val rotation = view.display?.rotation ?: Surface.ROTATION_0
  val matrix = Matrix()
  val cx = viewW / 2f
  val cy = viewH / 2f
  // Buffer kamera belakang berorientasi lanskap (sensor 90°)
  val camLong = max(previewSize.width, previewSize.height).toFloat()
  val camShort = min(previewSize.width, previewSize.height).toFloat()
  if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
    val viewRect = RectF(0f, 0f, viewW, viewH)
    val bufferRect = RectF(0f, 0f, camShort, camLong)
    bufferRect.offset(cx - bufferRect.centerX(), cy - bufferRect.centerY())
    matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
    val scale = max(viewH / camShort, viewW / camLong)
    matrix.postScale(scale, scale, cx, cy)
    matrix.postRotate(90f * (rotation - 2), cx, cy)
  } else {
    // Vertikal: isi buffer sudah tegak (camShort x camLong); lakukan center-crop
    val bufW = camShort
    val bufH = camLong
    val scale = max(viewW / bufW, viewH / bufH)
    matrix.setScale(scale * bufW / viewW, scale * bufH / viewH, cx, cy)
    if (rotation == Surface.ROTATION_180) matrix.postRotate(180f, cx, cy)
  }
  view.setTransform(matrix)
}

private class NativeCamera2Controller(
  private val onStreamReadyChanged: (Boolean) -> Unit
) {
  private var cameraDevice: CameraDevice? = null
  private var captureSession: CameraCaptureSession? = null
  private var previewSurface: Surface? = null
  private var backgroundThread: HandlerThread? = null
  private var backgroundHandler: Handler? = null
  private var isFlashAvailable: Boolean = false
  @Volatile
  private var torchEnabled: Boolean = false

  /** Ukuran buffer pratinjau kamera yang dipilih (untuk rotasi & crop pratinjau). */
  @Volatile
  var previewSize: Size? = null
    private set

  @SuppressLint("MissingPermission")
  fun start(context: Context, surfaceTexture: SurfaceTexture, width: Int, height: Int) {
    stop()
    try {
      val thread = HandlerThread("NativeARCameraThread").also { it.start() }
      val handler = Handler(thread.looper)
      backgroundThread = thread
      backgroundHandler = handler

      val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
      val cameraIdList = manager.cameraIdList
      if (cameraIdList.isEmpty()) return

      val selectedCameraId = cameraIdList.firstOrNull { id ->
        val chars = manager.getCameraCharacteristics(id)
        chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
      } ?: cameraIdList.first()

      val chars = manager.getCameraCharacteristics(selectedCameraId)
      isFlashAvailable = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
      val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
      val outputSizes = map?.getOutputSizes(SurfaceTexture::class.java)
      val chosenSize = outputSizes?.firstOrNull { it.width in 640..1920 && it.height in 480..1080 }
        ?: outputSizes?.firstOrNull()

      previewSize = chosenSize
      if (chosenSize != null) {
        surfaceTexture.setDefaultBufferSize(chosenSize.width, chosenSize.height)
      } else if (width > 0 && height > 0) {
        surfaceTexture.setDefaultBufferSize(width, height)
      }

      val surface = Surface(surfaceTexture)
      previewSurface = surface

      manager.openCamera(
        selectedCameraId,
        object : CameraDevice.StateCallback() {
          override fun onOpened(camera: CameraDevice) {
            cameraDevice = camera
            createPreviewSession(camera, surface, handler)
          }

          override fun onDisconnected(camera: CameraDevice) {
            runCatching { camera.close() }
            cameraDevice = null
          }

          override fun onError(camera: CameraDevice, error: Int) {
            runCatching { camera.close() }
            cameraDevice = null
          }
        },
        handler
      )
    } catch (_: Throwable) {
      // Gracefully keep spatial AR grid backdrop if camera hardware is unavailable
    }
  }

  private fun createPreviewSession(camera: CameraDevice, surface: Surface, handler: Handler) {
    try {
      val requestBuilder = buildPreviewRequest(camera, surface)

      @Suppress("DEPRECATION")
      camera.createCaptureSession(
        listOf(surface),
        object : CameraCaptureSession.StateCallback() {
          override fun onConfigured(session: CameraCaptureSession) {
            if (cameraDevice == null) return
            captureSession = session
            runCatching {
              session.setRepeatingRequest(requestBuilder.build(), null, handler)
              onStreamReadyChanged(true)
            }
          }

          override fun onConfigureFailed(session: CameraCaptureSession) {}
        },
        handler
      )
    } catch (_: Throwable) {}
  }

  private fun buildPreviewRequest(camera: CameraDevice, surface: Surface): CaptureRequest.Builder {
    return camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
      addTarget(surface)
      set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
      set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
      if (isFlashAvailable) {
        set(
          CaptureRequest.FLASH_MODE,
          if (torchEnabled) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF
        )
      }
    }
  }

  fun setTorch(enable: Boolean) {
    torchEnabled = enable
    try {
      if (!isFlashAvailable) return
      val session = captureSession ?: return
      val camera = cameraDevice ?: return
      val surface = previewSurface ?: return
      val handler = backgroundHandler ?: return
      val requestBuilder = buildPreviewRequest(camera, surface)
      session.setRepeatingRequest(requestBuilder.build(), null, handler)
    } catch (_: Throwable) {}
  }

  fun stop() {
    onStreamReadyChanged(false)
    runCatching { captureSession?.close() }
    captureSession = null
    runCatching { cameraDevice?.close() }
    cameraDevice = null
    runCatching { previewSurface?.release() }
    previewSurface = null
    runCatching { backgroundThread?.quitSafely() }
    backgroundThread = null
    backgroundHandler = null
  }
}
