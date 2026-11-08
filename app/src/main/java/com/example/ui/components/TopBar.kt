package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ARModule

@Composable
fun TopBar(
  currentModule: ARModule,
  hasCameraPermission: Boolean,
  isCameraActive: Boolean,
  onNavigateHome: () -> Unit,
  onToggleCamera: () -> Unit,
  showCameraButton: Boolean = true,
  onReload: () -> Unit,
  onOpenHelp: () -> Unit
) {
  val pulseScale = if (isCameraActive) {
    val infiniteTransition = rememberInfiniteTransition(label = "cam_pulse")
    val scale by infiniteTransition.animateFloat(
      initialValue = 1f,
      targetValue = 1.06f,
      animationSpec = infiniteRepeatable(
        animation = tween(1000, easing = LinearEasing),
        repeatMode = RepeatMode.Reverse
      ),
      label = "cam_scale"
    )
    scale
  } else {
    1f
  }

  val isHub = currentModule == ARModule.HUB

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .statusBarsPadding(),
    color = Color(0xFF003BB5),
    shadowElevation = if (isHub) 0.dp else 6.dp
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f)
      ) {
        if (!isHub) {
          IconButton(
            onClick = onNavigateHome,
            modifier = Modifier
              .size(40.dp)
              .testTag("btn_back_home")
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Kembali ke Beranda",
              tint = Color.White
            )
          }
          Spacer(modifier = Modifier.width(4.dp))
        }

        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0037B3))
            .border(1.2.dp, Color(0xFF66B8FF).copy(alpha = 0.7f), RoundedCornerShape(12.dp)),
          contentAlignment = Alignment.Center
        ) {
          if (isHub) {
            Image(
              painter = painterResource(id = R.drawable.ic_launcher_foreground_img),
              contentDescription = "Logo Transformath",
              contentScale = ContentScale.Crop,
              modifier = Modifier.size(44.dp)
            )
          } else {
            Text(text = currentModule.icon, fontSize = 20.sp)
          }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column {
          Text(
            text = if (isHub) "Transformath" else currentModule.title,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = if (isHub) "Belajar • Jelajah • Pahami" else currentModule.subtitle,
            color = Color(0xFFD6EAFF),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        if (showCameraButton) {
        // "Kamera AR" glossy blue pill button matching the Transformath reference header
        Box(
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .scale(pulseScale)
            .clip(RoundedCornerShape(50))
            .background(
              if (isCameraActive) {
                Brush.verticalGradient(listOf(Color(0xFF10B981), Color(0xFF059669)))
              } else {
                Brush.verticalGradient(listOf(Color(0xFF1EB6FF), Color(0xFF0077E6)))
              }
            )
            .border(
              1.5.dp,
              Color(0xFF7CE0FF).copy(alpha = 0.85f),
              RoundedCornerShape(50)
            )
            .clickable(onClick = onToggleCamera)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("btn_camera_status"),
          contentAlignment = Alignment.Center
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
          ) {
            Icon(
              imageVector = if (isCameraActive) Icons.Default.VideocamOff else Icons.Default.CameraAlt,
              contentDescription = if (isCameraActive) "Tutup Kamera" else "Kamera AR",
              tint = Color.White,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (isCameraActive) "AR ON" else "Kamera AR",
              color = Color.White,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }

        }

        // Circular gear/settings button matching the Transformath reference header
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(
              Brush.verticalGradient(listOf(Color(0xFF1D8CF8), Color(0xFF0055CC)))
            )
            .border(1.2.dp, Color(0xFF7CE0FF).copy(alpha = 0.65f), CircleShape)
            .clickable(onClick = onOpenHelp)
            .testTag("btn_help"),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.Settings,
            contentDescription = "Pengaturan & Bantuan Transformath",
            tint = Color.White,
            modifier = Modifier.size(20.dp)
          )
        }
      }
    }
  }
}
