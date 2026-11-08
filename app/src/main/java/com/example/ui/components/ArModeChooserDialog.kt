package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Pilihan cara memulai AR dari dalam modul:
 *  - AR Kamera: objek 3D modul tampil di atas tayangan kamera
 *  - Pindai QR di Buku: objek 3D muncul di atas QR modul ini pada buku
 */
@Composable
fun ArModeChooserDialog(
  moduleTitle: String,
  onCamera: () -> Unit,
  onScanQr: () -> Unit,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("dialog_ar_mode"),
    containerColor = Color.White,
    title = {
      Column {
        Text("Mulai Mode AR", color = Color(0xFF0A2463), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        Text(moduleTitle, color = Color(0xFF5E7194), fontSize = 12.sp)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ArModeOption(
          icon = Icons.Default.CameraAlt,
          title = "AR Kamera",
          description = "Objek 3D tampil di atas kamera. Arahkan ke lantai atau meja.",
          accent = Color(0xFF155FD6),
          testTag = "btn_ar_mode_camera",
          onClick = onCamera
        )
        ArModeOption(
          icon = Icons.Default.QrCodeScanner,
          title = "Pindai QR di Buku",
          description = "Arahkan kamera ke QR modul ini di buku. Objek muncul tepat di atas QR.",
          accent = Color(0xFFF5A623),
          testTag = "btn_ar_mode_qr",
          onClick = onScanQr
        )
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Batal", color = Color(0xFF0F4DB5), fontWeight = FontWeight.Bold) }
    }
  )
}

@Composable
private fun ArModeOption(
  icon: ImageVector,
  title: String,
  description: String,
  accent: Color,
  testTag: String,
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .background(Color(0xFFF2F7FF))
      .border(1.dp, Color(0xFFD6E0EF), RoundedCornerShape(16.dp))
      .clickable(onClick = onClick)
      .padding(12.dp)
      .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(
      modifier = Modifier
        .size(44.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(accent),
      contentAlignment = Alignment.Center
    ) {
      Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
    }
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
      Text(title, color = Color(0xFF0A2463), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
      Text(description, color = Color(0xFF475A7C), fontSize = 12.sp, lineHeight = 16.sp)
    }
  }
}
