package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun FloatingCameraFAB(
  isCameraActive: Boolean,
  hasCameraPermission: Boolean,
  onToggleCamera: () -> Unit,
  modifier: Modifier = Modifier
) {
  val infiniteTransition = rememberInfiniteTransition(label = "fab_pulse")
  val pulseScale by infiniteTransition.animateFloat(
    initialValue = 1f,
    targetValue = if (!isCameraActive) 1.05f else 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(1200, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "fab_scale"
  )

  Surface(
    modifier = modifier
      .scale(pulseScale)
      .clip(RoundedCornerShape(24.dp))
      .clickable(onClick = onToggleCamera)
      .testTag("btn_toggle_ar_camera"),
    shape = RoundedCornerShape(24.dp),
    shadowElevation = 8.dp,
    color = Color.Transparent
  ) {
    val bgBrush = if (isCameraActive) {
      Brush.horizontalGradient(
        listOf(Color(0xFFDC2626), Color(0xFF991B1B))
      )
    } else {
      Brush.horizontalGradient(
        listOf(Color(0xFF42AFFF), Color(0xFF10B981))
      )
    }

    val borderColor = if (isCameraActive) Color(0xFFFCA5A5) else Color(0xFFE2E8F0)

    Row(
      modifier = Modifier
        .background(bgBrush)
        .border(1.5.dp, borderColor.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
        .padding(horizontal = 11.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center
    ) {
      Icon(
        imageVector = if (isCameraActive) Icons.Default.VideocamOff else Icons.Default.CameraAlt,
        contentDescription = if (isCameraActive) "Tutup Kamera AR" else "Buka Mode AR Kamera",
        tint = if (isCameraActive) Color.White else Color(0xFF061A14),
        modifier = Modifier.size(16.dp)
      )

      Spacer(modifier = Modifier.width(5.dp))

      Text(
        text = when {
          isCameraActive -> "AR Aktif"
          !hasCameraPermission -> "Izin AR"
          else -> "Mode AR"
        },
        color = if (isCameraActive) Color.White else Color(0xFF061A14),
        fontSize = 11.5.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.2.sp
      )
    }
  }
}
