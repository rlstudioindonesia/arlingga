package com.example.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ARModule
import com.example.ui.components.DilatasiMarkerAROverlay
import com.example.ui.components.NativeARCameraPreview
import com.example.util.BarcodeDecoder
import com.example.util.ScannedBarcodeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ARBarcodeScannerScreen(
  hasCameraPermission: Boolean,
  onRequestPermission: () -> Unit,
  onNavigateHome: () -> Unit,
  onOpenModule: (ARModule) -> Unit = {}
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  var isFlashlightOn by remember { mutableStateOf(false) }
  var textureViewRef by remember { mutableStateOf<TextureView?>(null) }

  // QR Marker Anchor state: spawns the 3D AR directly at the QR code position
  var isMarkerARActive by remember { mutableStateOf(false) }
  var activeMarkerModule by remember { mutableStateOf(ARModule.KOORDINAT) }
  var qrAnchorX by remember { mutableFloatStateOf(0.5f) }
  var qrAnchorY by remember { mutableFloatStateOf(0.46f) }
  var qrAnchorScale by remember { mutableFloatStateOf(1.0f) }
  var lastLiveTrackMillis by remember { mutableLongStateOf(0L) }
  var isQrCurrentlyVisible by remember { mutableStateOf(false) }

  fun anchorARAtBarcode(result: ScannedBarcodeResult, fromLiveCamera: Boolean) {
    val detectedModule = ARModule.fromBarcodeText(result.rawText) ?: activeMarkerModule
    activeMarkerModule = detectedModule
    qrAnchorX = result.normalizedCenterX
    qrAnchorY = result.normalizedCenterY
    qrAnchorScale = result.normalizedScale
    isMarkerARActive = true
    if (fromLiveCamera) {
      lastLiveTrackMillis = System.currentTimeMillis()
      isQrCurrentlyVisible = true
    }
  }

  // Zero-permission Android Photo Picker for scanning a QR barcode image from gallery
  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri: Uri? ->
    if (uri != null) {
      coroutineScope.launch {
        try {
          val result = withContext(Dispatchers.Default) {
            context.contentResolver.openInputStream(uri)?.use { stream ->
              val bitmap = BitmapFactory.decodeStream(stream)
              if (bitmap != null) BarcodeDecoder.decode(bitmap) else null
            }
          }
          if (result != null) {
            anchorARAtBarcode(result, fromLiveCamera = false)
          } else {
            Toast.makeText(context, "Tidak ada QR/barcode terdeteksi pada gambar", Toast.LENGTH_SHORT).show()
          }
        } catch (e: Exception) {
          Toast.makeText(context, "Gagal memproses gambar: ${e.message}", Toast.LENGTH_SHORT).show()
        }
      }
    }
  }

  // Real-time QR Marker Detector & Tracker: continuously samples the camera feed to detect and track the QR point
  LaunchedEffect(textureViewRef, hasCameraPermission) {
    if (!hasCameraPermission) return@LaunchedEffect

    while (isActive) {
      delay(260)
      val tv = textureViewRef
      if (tv != null && tv.isAvailable) {
        val bitmap = runCatching { tv.bitmap }.getOrNull()
        if (bitmap != null) {
          val decoded = withContext(Dispatchers.Default) {
            BarcodeDecoder.decode(bitmap)
          }
          if (decoded != null && decoded.rawText.isNotBlank()) {
            anchorARAtBarcode(decoded, fromLiveCamera = true)
          } else if (isMarkerARActive) {
            val elapsed = System.currentTimeMillis() - lastLiveTrackMillis
            if (elapsed > 1400L) {
              isQrCurrentlyVisible = false
            }
          }
        }
      }
    }
  }

  // Laser Scan Beam Animation (shown while searching for QR marker)
  val infiniteTransition = rememberInfiniteTransition(label = "laser_anim")
  val laserProgress by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 2000, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "laser_progress"
  )

  BackHandler {
    if (isMarkerARActive) {
      isMarkerARActive = false
      isQrCurrentlyVisible = false
    } else {
      onNavigateHome()
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFF0F172A))
  ) {
    // 1. Live Camera Preview (always stays active underneath the 3D QR Marker AR)
    if (hasCameraPermission) {
      NativeARCameraPreview(
        modifier = Modifier.fillMaxSize(),
        isFlashlightOn = isFlashlightOn,
        onTextureViewCreated = { tv ->
          textureViewRef = tv
        }
      )
    } else {
      // Permission required state
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0xFF0A0F1D))
          .padding(24.dp),
        contentAlignment = Alignment.Center
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          Icon(
            imageVector = Icons.Default.CameraAlt,
            contentDescription = null,
            tint = Color(0xFF38BDF8),
            modifier = Modifier.size(64.dp)
          )
          Text(
            text = "Akses Kamera Diperlukan",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = "Kamera diperlukan untuk memindai QR sebagai titik munculnya objek 3D AR Dilatasi.",
            color = Color(0xFF94A3B8),
            fontSize = 13.sp,
            textAlign = TextAlign.Center
          )
          Button(
            onClick = onRequestPermission,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.testTag("btn_request_barcode_camera")
          ) {
            Text("Izinkan Akses Kamera", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    // 2. Viewfinder Reticle (visible while scanning for QR marker; hides when 3D AR spawns on the QR point)
    AnimatedVisibility(
      visible = !isMarkerARActive,
      enter = fadeIn(),
      exit = fadeOut()
    ) {
      ScannerViewfinderOverlay(
        modifier = Modifier.fillMaxSize(),
        laserProgress = laserProgress,
        isSuccess = false
      )
    }

    // 3. Direct Three.js 3D AR Overlay anchored right on the scanned QR Code point (pre-warmed, NO page redirect!)
    DilatasiMarkerAROverlay(
      isVisible = isMarkerARActive,
      targetModule = activeMarkerModule,
      qrNormalizedX = qrAnchorX,
      qrNormalizedY = qrAnchorY,
      qrNormalizedScale = qrAnchorScale,
      isQrLiveTracked = isQrCurrentlyVisible,
      onRescan = {
        isMarkerARActive = false
        isQrCurrentlyVisible = false
      },
      modifier = Modifier.fillMaxSize()
    )

    // 4. Floating Top Bar (Back Button, Title Badge, Rescan/Torch/Gallery actions)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      // Back Button
      Box(
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(Color(0xCC0F172A))
          .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
          .clickable {
            if (isMarkerARActive) {
              isMarkerARActive = false
              isQrCurrentlyVisible = false
            } else {
              onNavigateHome()
            }
          }
          .testTag("btn_back_from_barcode"),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = "Kembali",
          tint = Color.White,
          modifier = Modifier.size(22.dp)
        )
      }

      // Scanner / Active QR Marker Title Badge
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xCC0F172A),
        border = BorderStroke(
          1.dp,
          if (isMarkerARActive) Color(0xFF00F0FF).copy(alpha = 0.6f)
          else Color.White.copy(alpha = 0.2f)
        ),
        shadowElevation = 6.dp
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(
            imageVector = Icons.Default.QrCodeScanner,
            contentDescription = null,
            tint = if (isMarkerARActive) Color(0xFF00F0FF) else Color(0xFFFFB300),
            modifier = Modifier.size(18.dp)
          )
          Text(
            text = if (isMarkerARActive) "${activeMarkerModule.title} (Titik QR)" else "Pindai QR AR Matematika",
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }

      // Actions: Flashlight & Gallery
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Flashlight Torch Toggle
        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (isFlashlightOn) Color(0xFFFFB300).copy(alpha = 0.4f) else Color(0xCC0F172A))
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable { isFlashlightOn = !isFlashlightOn }
            .testTag("btn_toggle_torch"),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = if (isFlashlightOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
            contentDescription = "Lampu Senter",
            tint = if (isFlashlightOn) Color(0xFFFFB300) else Color.White,
            modifier = Modifier.size(20.dp)
          )
        }

        // Pick QR from Gallery using zero-permission Photo Picker
        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Color(0xCC0F172A))
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable {
              photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            }
            .testTag("btn_pick_gallery_barcode"),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.Image,
            contentDescription = "Pindai QR dari Galeri",
            tint = Color.White,
            modifier = Modifier.size(20.dp)
          )
        }
      }
    }

    // 5. Bottom Guidance & Instant QR Marker Triggers (shown while scanning before QR is locked)
    AnimatedVisibility(
      visible = !isMarkerARActive,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .navigationBarsPadding()
        .padding(bottom = 20.dp, start = 14.dp, end = 14.dp)
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        // Instant test buttons for emulator / quick testing without physical QR printout
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xE62E1418),
            border = BorderStroke(1.5.dp, Color(0xFFFF6B6B)),
            shadowElevation = 8.dp,
            modifier = Modifier
              .clip(RoundedCornerShape(50))
              .clickable {
                anchorARAtBarcode(
                  ScannedBarcodeResult(
                    rawText = ARModule.KOORDINAT.sampleBarcodePayload,
                    format = "QR_CODE",
                    normalizedCenterX = 0.5f,
                    normalizedCenterY = 0.46f,
                    normalizedScale = 1.0f
                  ),
                  fromLiveCamera = false
                )
              }
              .testTag("btn_sim_barcode_koordinat")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              Text(
                text = "🦅 Koordinat",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xE60D281D),
            border = BorderStroke(1.5.dp, Color(0xFF10B981)),
            shadowElevation = 8.dp,
            modifier = Modifier
              .clip(RoundedCornerShape(50))
              .clickable {
                anchorARAtBarcode(
                  ScannedBarcodeResult(
                    rawText = ARModule.TRANSLASI.sampleBarcodePayload,
                    format = "QR_CODE",
                    normalizedCenterX = 0.5f,
                    normalizedCenterY = 0.46f,
                    normalizedScale = 1.0f
                  ),
                  fromLiveCamera = false
                )
              }
              .testTag("btn_sim_barcode_translasi")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              Text(
                text = "🌍 Translasi",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xE60B2230),
            border = BorderStroke(1.5.dp, Color(0xFF06B6D4)),
            shadowElevation = 8.dp,
            modifier = Modifier
              .clip(RoundedCornerShape(50))
              .clickable {
                anchorARAtBarcode(
                  ScannedBarcodeResult(
                    rawText = ARModule.REFLEKSI.sampleBarcodePayload,
                    format = "QR_CODE",
                    normalizedCenterX = 0.5f,
                    normalizedCenterY = 0.46f,
                    normalizedScale = 1.0f
                  ),
                  fromLiveCamera = false
                )
              }
              .testTag("btn_sim_barcode_refleksi")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              Text(
                text = "🪞 Refleksi",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xE6142618),
            border = BorderStroke(1.5.dp, Color(0xFF4CAF50)),
            shadowElevation = 8.dp,
            modifier = Modifier
              .clip(RoundedCornerShape(50))
              .clickable {
                anchorARAtBarcode(
                  ScannedBarcodeResult(
                    rawText = ARModule.ROTASI.sampleBarcodePayload,
                    format = "QR_CODE",
                    normalizedCenterX = 0.5f,
                    normalizedCenterY = 0.46f,
                    normalizedScale = 1.0f
                  ),
                  fromLiveCamera = false
                )
              }
              .testTag("btn_sim_barcode_rotasi")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              Text(
                text = "🔄 Rotasi",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xE60A1914),
            border = BorderStroke(1.5.dp, Color(0xFF00F0FF)),
            shadowElevation = 8.dp,
            modifier = Modifier
              .clip(RoundedCornerShape(50))
              .clickable {
                anchorARAtBarcode(
                  ScannedBarcodeResult(
                    rawText = ARModule.DILATASI.sampleBarcodePayload,
                    format = "QR_CODE",
                    normalizedCenterX = 0.5f,
                    normalizedCenterY = 0.46f,
                    normalizedScale = 1.0f
                  ),
                  fromLiveCamera = false
                )
              }
              .testTag("btn_sim_barcode_dilatasi")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              Text(
                text = "🐘 Dilatasi",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }

        Surface(
          shape = RoundedCornerShape(24.dp),
          color = Color(0xD90F172A),
          border = BorderStroke(1.dp, Color(0xFFFFB300).copy(alpha = 0.4f)),
          shadowElevation = 8.dp
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Text(
              text = "Arahkan kamera ke QR Code Koordinat / Translasi / Refleksi / Rotasi / Dilatasi",
              color = Color.White,
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = "QR Code digunakan sebagai titik marker untuk memunculkan objek 3D AR secara langsung",
              color = Color(0xFFCBD5E1),
              fontSize = 11.5.sp,
              textAlign = TextAlign.Center
            )
          }
        }
      }
    }
  }
}

/**
 * Clean camera viewfinder with targeting corners and an animated laser scan line
 */
@Composable
private fun ScannerViewfinderOverlay(
  modifier: Modifier = Modifier,
  laserProgress: Float,
  isSuccess: Boolean
) {
  Canvas(modifier = modifier) {
    val boxWidth = size.width * 0.72f
    val boxHeight = boxWidth * 0.95f
    val left = (size.width - boxWidth) / 2f
    val top = (size.height - boxHeight) * 0.36f
    val right = left + boxWidth
    val bottom = top + boxHeight
    val cornerLen = 34.dp.toPx()
    val strokeW = 3.5.dp.toPx()

    val cornerColor = if (isSuccess) Color(0xFF10B981) else Color(0xFFFFB300)

    // Semi-transparent darkened background outside the scanner square
    drawRect(Color(0x77000000), Offset(0f, 0f), Size(size.width, top))
    drawRect(Color(0x77000000), Offset(0f, bottom), Size(size.width, size.height - bottom))
    drawRect(Color(0x77000000), Offset(0f, top), Size(left, boxHeight))
    drawRect(Color(0x77000000), Offset(right, top), Size(size.width - right, boxHeight))

    // 4 Corner Brackets
    // Top-Left
    drawLine(cornerColor, Offset(left, top), Offset(left + cornerLen, top), strokeW)
    drawLine(cornerColor, Offset(left, top), Offset(left, top + cornerLen), strokeW)
    // Top-Right
    drawLine(cornerColor, Offset(right, top), Offset(right - cornerLen, top), strokeW)
    drawLine(cornerColor, Offset(right, top), Offset(right, top + cornerLen), strokeW)
    // Bottom-Left
    drawLine(cornerColor, Offset(left, bottom), Offset(left + cornerLen, bottom), strokeW)
    drawLine(cornerColor, Offset(left, bottom), Offset(left, bottom - cornerLen), strokeW)
    // Bottom-Right
    drawLine(cornerColor, Offset(right, bottom), Offset(right - cornerLen, bottom), strokeW)
    drawLine(cornerColor, Offset(right, bottom), Offset(right, bottom - cornerLen), strokeW)

    // Sweeping Animated Laser Beam (active when scanning)
    if (!isSuccess) {
      val laserY = top + (bottom - top) * laserProgress
      drawLine(
        brush = Brush.horizontalGradient(
          colors = listOf(
            Color.Transparent,
            Color(0xFFFFB300).copy(alpha = 0.5f),
            Color(0xFFFFB300),
            Color(0xFFFFB300).copy(alpha = 0.5f),
            Color.Transparent
          ),
          startX = left,
          endX = right
        ),
        start = Offset(left, laserY),
        end = Offset(right, laserY),
        strokeWidth = 3.dp.toPx()
      )
    }
  }
}
