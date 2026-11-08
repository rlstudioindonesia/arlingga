package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme =
  darkColorScheme(
    primary = TransformathBlueLight,
    onPrimary = TransformathNavyDeep,
    secondary = TransformathYellow,
    onSecondary = TransformathNavyDeep,
    tertiary = TransformathBlueSoft,
    background = TransformathNavyDeep,
    surface = Color(0xFF0F2350),
    onBackground = Color.White,
    onSurface = Color.White,
  )

private val LightColorScheme =
  lightColorScheme(
    primary = TransformathBlue,
    onPrimary = Color.White,
    secondary = TransformathYellow,
    onSecondary = TransformathNavyDeep,
    tertiary = TransformathNavy,
    background = TransformathBackground,
    surface = Color.White,
    onBackground = TransformathText,
    onSurface = TransformathText,
  )

/**
 * Tema aplikasi memakai palet Transformath yang tetap, sehingga warna dialog,
 * tombol, dan kontrol sama di semua perangkat. Warna dinamis (Material You)
 * tidak dipakai karena akan membuat tampilan berbeda-beda mengikuti wallpaper.
 */
@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
