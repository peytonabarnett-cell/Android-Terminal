package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalTerminalPalette = staticCompositionLocalOf { TerminalPalettes.ObsidianPhosphor }

@Composable
fun AndroidTerminalTheme(
  palette: TerminalPalette = TerminalPalettes.ObsidianPhosphor,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    darkColorScheme(
      primary = palette.accent,
      onPrimary = Color(0xFF06100A),
      primaryContainer = palette.surfaceElevated,
      onPrimaryContainer = palette.foreground,
      secondary = palette.info,
      onSecondary = Color(0xFF061018),
      secondaryContainer = palette.surfaceElevated,
      onSecondaryContainer = palette.foreground,
      tertiary = palette.warning,
      background = palette.background,
      onBackground = palette.foreground,
      surface = palette.surface,
      onSurface = palette.foreground,
      surfaceVariant = palette.surfaceElevated,
      onSurfaceVariant = palette.foregroundMuted,
      outline = palette.border,
      error = palette.error,
      onError = Color(0xFF1F0808),
    )

  CompositionLocalProvider(LocalTerminalPalette provides palette) {
    MaterialTheme(colorScheme = colorScheme, typography = AppTypography, content = content)
  }
}
