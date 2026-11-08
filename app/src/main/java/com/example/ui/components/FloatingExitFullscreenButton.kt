package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
fun FloatingExitFullscreenButton(onClick: () -> Unit) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(16.dp),
    contentAlignment = Alignment.TopEnd
  ) {
    Box(
      modifier = Modifier
        .statusBarsPadding()
        .size(44.dp)
        .clip(CircleShape)
        .background(Color(0xD90A3277))
        .clickable(onClick = onClick)
        .testTag("btn_exit_fullscreen"),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = Icons.Default.FullscreenExit,
        contentDescription = "Keluar Mode Layar Penuh",
        tint = Color.White,
        modifier = Modifier.size(24.dp)
      )
    }
  }
}
