package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CameraPermissionBanner(onRequestPermission: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(Color(0xFFEA580C))
      .padding(horizontal = 14.dp, vertical = 8.dp)
      .testTag("camera_permission_banner"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Text(
      text = "Kamera belum diizinkan. Aktifkan untuk fitur Augmented Reality di dunia nyata.",
      color = Color.White,
      fontSize = 11.sp,
      fontWeight = FontWeight.Medium,
      modifier = Modifier.weight(1f)
    )
    Button(
      onClick = onRequestPermission,
      colors = ButtonDefaults.buttonColors(containerColor = Color.White),
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
      shape = RoundedCornerShape(8.dp),
      modifier = Modifier
        .height(32.dp)
        .testTag("btn_grant_camera")
    ) {
      Text(
        text = "Aktifkan",
        color = Color(0xFFEA580C),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold
      )
    }
  }
}
