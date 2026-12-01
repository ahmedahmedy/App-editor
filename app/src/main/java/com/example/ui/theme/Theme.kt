package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val StudioDarkColorScheme = darkColorScheme(
  primary = CoralAccent,
  onPrimary = InkPrimary,
  primaryContainer = CoralAccentSoft,
  onPrimaryContainer = InkPrimary,
  secondary = CyanAccent,
  onSecondary = StudioObsidian,
  tertiary = AudioViolet,
  onTertiary = InkPrimary,
  background = StudioObsidian,
  onBackground = InkPrimary,
  surface = StudioSurface,
  onSurface = InkPrimary,
  surfaceVariant = StudioSurfaceElevated,
  onSurfaceVariant = InkSecondary,
  outline = StudioBorder,
  error = DangerRed,
  onError = InkPrimary,
)

@Composable
fun CutFrameTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = StudioDarkColorScheme,
    typography = Typography,
    content = content,
  )
}
