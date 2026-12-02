package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
  primary = BlenderOrange,
  onPrimary = TextOnOrange,
  primaryContainer = BlenderOrangeDark,
  onPrimaryContainer = TextPrimary,
  secondary = BlenderBlue,
  onSecondary = TextPrimary,
  secondaryContainer = BlenderCardBg,
  onSecondaryContainer = TextPrimary,
  tertiary = BlenderCyan,
  onTertiary = TextPrimary,
  background = BlenderDarkBase,
  onBackground = TextPrimary,
  surface = BlenderPanelBg,
  onSurface = TextPrimary,
  surfaceVariant = BlenderPanelSurface,
  onSurfaceVariant = TextSecondary,
  outline = BlenderBorder,
  error = BlenderRed,
  onError = TextPrimary
)

@Composable
fun MyApplicationTheme(
  content: @Composable () -> Unit,
) {
  // Always use the professional Blender Dark Studio theme for consistency
  MaterialTheme(
    colorScheme = DarkColorScheme,
    typography = Typography,
    content = content
  )
}
