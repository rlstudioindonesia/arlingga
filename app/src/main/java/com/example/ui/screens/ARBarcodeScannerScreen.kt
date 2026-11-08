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
import com.example.ui.components.MarkerDisplayMode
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
  onOpenModule: (ARModule) -> Unit = {},
  /** Bila dibuka dari tombol Mode AR sebuah modul: hanya QR modul itu yang diterima. */
  lockedModule: ARModule? = null
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  var isFlashlightOn by remember { mutableStateOf(false) }
  var textureViewRef by remember { mutableStateOf<TextureView?>(null) }

  // QR Marker Anchor state: spawns the 3D AR directly at the QR code position
  var isMarkerARActive by remember { mutableStateOf(false) }
  var activeMarkerModule by remember { mutableStateOf(lockedModule ?: ARModule.KOORDINAT) }
  var qrAnchorX by remember { mutableFloatStateOf(0.5f) }
  var qrAnchorY by remember { mutableFloatStateOf(0.46f) }
  var qrAnchorScale by remember { mutableFloatStateOf(1.0f) }
  var lastLiveTrackMillis by remember { mutableLongStateOf(0L) }
  var isQrCurrentlyVisible by remember { mutableStateOf(false) }
  var qrAnchorWidth by remember { mutableFloatStateOf(0.42f) }
  // Mode tampilan: ikuti ukuran QR (default) atau tampilan besar tanpa QR
  var displayMode by remember { mutableStateOf(MarkerDisplayMode.QR_SIZE) }
  var lastUnknownToastMillis by remember { mutableLongStateOf(0L) }

  fun anchorARAtBarcode(result: ScannedBarcodeResult, fromLiveCamera: Boolean) {
    // Hanya QR milik modul AR Transformath yang memunculkan AR; QR lain diabaikan.
    val detectedModule = ARModule.fromBarcodeText(result.rawText)
    if (detectedModule == null) {
      val now = System.currentTimeMillis()
      if (!fromLiveCamera || now - lastUnknownToastMillis > 4000L) {
        lastUnknownToastMillis = now
        Toast.makeText(
          context,
          "QR ini bukan QR modul AR Transformath",
          Toast.LENGTH_SHORT
        ).show()
      }
      return
    }
    if (lockedModule != null && detectedModule != lockedModule) {
      val now = System.currentTimeMillis()
      if (!fromLiveCamera || now - lastUnknownToastMillis > 4000L) {
        lastUnknownToastMillis = now
        Toast.makeText(
          context,
          "QR ini untuk ${detectedModule.title}. Pindai QR ${lockedModule.title}.",
          Toast.LENGTH_SHORT
        ).show()
      }
      return
    }
    val moduleChanged = detectedModule != activeMarkerModule || !isMarkerARActive
    activeMarkerModule = detectedModule
    // Di mode Layar Penuh, posisi QR tidak dipakai (objek tetap besar & stabil)
    if (displayMode == MarkerDisplayMode.QR_SIZE || moduleChanged) {
      qrAnchorX = result.normalizedCenterX
      qrAnchorY = result.normalizedCenterY
      qrAnchorScale = result.normalizedScale
      if (result.normalizedWidth > 0f) qrAnchorWidth = result.normalizedWidth
    }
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
        // Setengah resolusi: salinan frame ~4x lebih ringan (posisi QR tetap relatif 0..1)
        val bitmap = runCatching {
          if (tv.width > 2 && tv.height > 2) tv.getBitmap(tv.width / 2, tv.height / 2) else tv.bitmap
        }.getOrNull()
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
      .background(Color(0xFF06204F))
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
          .background(Color(0xFF06204F))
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
            tint = Color(0xFF42AFFF),
            modifier = Modifier.size(64.dp)
          )
          Text(
            text = "Akses Kamera Diperlukan",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = "Kamera diperlukan untuk memindai QR sebagai titik munculnya objek 3D AR.",
            color = Color(0xFFB5C4DC),
            fontSize = 13.sp,
            textAlign = TextAlign.Center
          )
          Button(
            onClick = onRequestPermission,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFC233)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.testTag("btn_request_barcode_camera")
          ) {
            Text("Izinkan Akses Kamera", color = Color(0xFF06204F), fontWeight = FontWeight.Bold)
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
      qrNormalizedWidth = qrAnchorWidth,
      displayMode = displayMode,
      onRescan = {
        isMarkerARActive = false
        isQrCurrentlyVisible = false
      },
      modifier = Modifier.fillMaxSize()
    )

    // 4. Floating Top Bar (Kembali, Judul / Pilihan Mode Tampilan, Senter, Galeri)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      ScannerRoundButton(
        onClick = {
          if (isMarkerARActive) {
            isMarkerARActive = false
            isQrCurrentlyVisible = false
          } else {
            onNavigateHome()
          }
        },
        testTag = "btn_back_from_barcode"
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = "Kembali",
          tint = Color.White,
          modifier = Modifier.size(22.dp)
        )
      }

      Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
        if (isMarkerARActive) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MarkerModeToggle(
              mode = displayMode,
              isQrTracked = isQrCurrentlyVisible,
              onModeChange = { displayMode = it }
            )
            Text(
              text = if (displayMode == MarkerDisplayMode.FULL_SCREEN) {
                "Ketuk 2x di lantai untuk memindah objek"
              } else if (isQrCurrentlyVisible) {
                "Objek mengikuti posisi & ukuran QR"
              } else {
                "Arahkan kamera kembali ke QR"
              },
              color = Color.White,
              fontSize = 10.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(50))
                .background(ScannerColors.Glass)
                .padding(horizontal = 8.dp, vertical = 2.dp)
            )
          }
        } else {
          Surface(
            shape = RoundedCornerShape(22.dp),
            color = ScannerColors.Glass,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
            shadowElevation = 6.dp
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Icon(
                imageVector = Icons.Default.QrCodeScanner,
                contentDescription = null,
                tint = ScannerColors.Accent,
                modifier = Modifier.size(18.dp)
              )
              Text(
                text = if (lockedModule != null) "Pindai QR ${lockedModule.title.removeSuffix(" AR")}" else "Pindai QR AR",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
              )
            }
          }
        }
      }

      ScannerRoundButton(
        onClick = { isFlashlightOn = !isFlashlightOn },
        testTag = "btn_toggle_torch",
        active = isFlashlightOn
      ) {
        Icon(
          imageVector = if (isFlashlightOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
          contentDescription = "Lampu Senter",
          tint = if (isFlashlightOn) ScannerColors.Navy else Color.White,
          modifier = Modifier.size(20.dp)
        )
      }

      if (!isMarkerARActive) {
        ScannerRoundButton(
          onClick = {
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          testTag = "btn_pick_gallery_barcode"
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

    // 5. Panduan bawah + tombol uji cepat (hanya saat mencari QR)
    AnimatedVisibility(
      visible = !isMarkerARActive,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .navigationBarsPadding()
        .padding(bottom = 18.dp, start = 12.dp, end = 12.dp)
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = ScannerColors.Glass,
          border = BorderStroke(1.dp, ScannerColors.Accent.copy(alpha = 0.45f)),
          shadowElevation = 8.dp
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Text(
              text = if (lockedModule != null) "Arahkan kamera ke QR ${lockedModule.title} di buku" else "Arahkan kamera ke QR modul AR",
              color = Color.White,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
              text = "Objek 3D muncul tepat di atas QR dengan ukuran selebar QR. " +
                "Pilih \"AR Besar\" untuk tampilan besar di lantai tanpa QR.",
              color = ScannerColors.TextSoft,
              fontSize = 11.5.sp,
              lineHeight = 15.sp,
              textAlign = TextAlign.Center
            )
          }
        }

        Text(
          text = "Tanpa QR cetak? Coba langsung:",
          color = Color.White.copy(alpha = 0.85f),
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold
        )

        // Tombol uji cepat untuk mencoba tanpa QR fisik — gaya seragam untuk semua modul
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          (if (lockedModule != null) listOf(lockedModule) else ARModule.interactiveModules).forEach { module ->
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = ScannerColors.Glass,
              border = BorderStroke(1.dp, ScannerColors.Sky.copy(alpha = 0.55f)),
              shadowElevation = 6.dp,
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .clickable {
                  anchorARAtBarcode(
                    ScannedBarcodeResult(
                      rawText = module.sampleBarcodePayload,
                      format = "QR_CODE",
                      normalizedCenterX = 0.5f,
                      normalizedCenterY = 0.46f,
                      normalizedScale = 1.0f,
                      normalizedWidth = 0.42f
                    ),
                    fromLiveCamera = false
                  )
                }
                .testTag("btn_sim_barcode_${module.name.lowercase()}")
            ) {
              Column(
                modifier = Modifier.padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally
              ) {
                Text(text = module.icon, fontSize = 16.sp)
                Text(
                  text = module.title.removeSuffix(" AR"),
                  color = Color.White,
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1
                )
              }
            }
          }
        }
      }
    }
  }
}

/** Palet Transformath untuk layar pindai (sama dengan Beranda & modul AR). */
private object ScannerColors {
  val Navy = Color(0xFF0A3277)
  val NavyDeep = Color(0xFF06204F)
  val Glass = Color(0xD90A3277)
  val Primary = Color(0xFF155FD6)
  val Sky = Color(0xFF42AFFF)
  val Accent = Color(0xFFFFC233)
  val Success = Color(0xFF22C55E)
  val TextSoft = Color(0xFFD6E4FA)
}

@Composable
private fun ScannerRoundButton(
  onClick: () -> Unit,
  testTag: String,
  active: Boolean = false,
  content: @Composable () -> Unit
) {
  Box(
    modifier = Modifier
      .size(46.dp)
      .clip(CircleShape)
      .background(if (active) ScannerColors.Accent else ScannerColors.Glass)
      .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
      .clickable(onClick = onClick)
      .testTag(testTag),
    contentAlignment = Alignment.Center
  ) {
    content()
  }
}

/**
 * Pilihan mode tampilan setelah QR terdeteksi:
 *  - "Ukuran QR": objek 3D menempel di QR dan ukurannya mengikuti QR
 *  - "AR Besar": tanpa QR, objek 3D tampil besar berdiri di titik lantai
 *    (ketuk 2x di lantai untuk memindahkan titiknya)
 * Titik kecil menunjukkan apakah QR sedang terlacak kamera.
 */
@Composable
private fun MarkerModeToggle(
  mode: MarkerDisplayMode,
  isQrTracked: Boolean,
  onModeChange: (MarkerDisplayMode) -> Unit
) {
  Surface(
    shape = RoundedCornerShape(50),
    color = ScannerColors.Glass,
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
    shadowElevation = 6.dp
  ) {
    Row(
      modifier = Modifier.padding(3.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      listOf(
        MarkerDisplayMode.QR_SIZE to "Ukuran QR",
        MarkerDisplayMode.FULL_SCREEN to "AR Besar"
      ).forEach { (option, label) ->
        val selected = option == mode
        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) ScannerColors.Accent else Color.Transparent)
            .clickable { onModeChange(option) }
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("btn_marker_mode_${option.jsValue}"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          if (option == MarkerDisplayMode.QR_SIZE) {
            Box(
              modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (isQrTracked) ScannerColors.Success else Color(0xFFF87171))
            )
          }
          Text(
            text = label,
            color = if (selected) ScannerColors.NavyDeep else Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
          )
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

    val cornerColor = if (isSuccess) Color(0xFF10B981) else Color(0xFFFFC233)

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
            Color(0xFFFFC233).copy(alpha = 0.5f),
            Color(0xFFFFC233),
            Color(0xFFFFC233).copy(alpha = 0.5f),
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
