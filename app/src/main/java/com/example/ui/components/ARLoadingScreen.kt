package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import kotlinx.coroutines.delay

@Composable
fun ARLoadingScreen(
  isInitialLaunch: Boolean,
  moduleTitle: String,
  modifier: Modifier = Modifier
) {
  var targetProgress by remember { mutableFloatStateOf(0.28f) }

  LaunchedEffect(isInitialLaunch, moduleTitle) {
    targetProgress = 0.48f
    delay(260)
    targetProgress = 0.76f
    delay(420)
    targetProgress = 0.96f
  }

  val animatedProgress by animateFloatAsState(
    targetValue = targetProgress,
    animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
    label = "splash_progress"
  )

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .background(Color(0xFF0048C8))
      .testTag("ar_loading_screen")
  ) {
    val screenHeight = maxHeight

    // Full-bleed Transformath Loading Screen artwork extracted from the reference design
    Image(
      painter = painterResource(id = R.drawable.ar_matematika_splash_bg),
      contentDescription = "Transformath Loading Screen",
      contentScale = ContentScale.Crop,
      alignment = Alignment.TopCenter,
      modifier = Modifier.fillMaxSize()
    )

    // Progress bar and "Memuat aplikasi..." positioned on the soft cloud bed above the bottom waves
    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(
          start = 32.dp,
          end = 32.dp,
          bottom = (screenHeight * 0.115f).coerceIn(64.dp, 124.dp)
        ),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      // White-bordered pill progress bar with soft ice-blue track and vibrant blue fill
      Box(
        modifier = Modifier
          .fillMaxWidth(0.78f)
          .widthIn(max = 310.dp)
          .height(24.dp)
          .shadow(elevation = 6.dp, shape = CircleShape)
          .clip(CircleShape)
          .background(Color(0xFFDCEEFF))
          .border(width = 3.dp, color = Color.White, shape = CircleShape)
          .padding(3.dp)
      ) {
        Box(
          modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(animatedProgress.coerceIn(0.18f, 1f))
            .clip(CircleShape)
            .background(
              Brush.horizontalGradient(
                colors = listOf(
                  Color(0xFF0062FF),
                  Color(0xFF00B4FF)
                )
              )
            )
        )
      }

      Spacer(modifier = Modifier.height(14.dp))

      val statusMessage = if (!isInitialLaunch && moduleTitle.isNotBlank()) {
        "Memuat $moduleTitle..."
      } else {
        "Memuat aplikasi..."
      }

      Text(
        text = statusMessage,
        color = Color(0xFF042E82),
        fontSize = 15.5.sp,
        fontWeight = FontWeight.ExtraBold,
        textAlign = TextAlign.Center,
        lineHeight = 20.sp
      )
    }
  }
}
