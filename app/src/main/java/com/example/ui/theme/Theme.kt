package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.engine.AppThemeMode

@Immutable
data class StudioPalette(
  val darkBase: Color,
  val header: Color,
  val panelBg: Color,
  val panelSurface: Color,
  val cardBg: Color,
  val buttonSurface: Color,
  val border: Color,
  val borderBright: Color,
  val accent: Color,
  val accentLight: Color,
  val accentDark: Color,
  val secondaryAccent: Color,
  val positive: Color,
  val danger: Color,
  val warning: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val textMuted: Color,
  val textOnAccent: Color,
  val isLight: Boolean,
  val isMonochrome: Boolean
)

val BlenderDarkPalette = StudioPalette(
  darkBase = BlenderDarkBase,
  header = BlenderHeader,
  panelBg = BlenderPanelBg,
  panelSurface = BlenderPanelSurface,
  cardBg = BlenderCardBg,
  buttonSurface = BlenderButtonSurface,
  border = BlenderBorder,
  borderBright = BlenderBorderBright,
  accent = BlenderOrange,
  accentLight = BlenderOrangeLight,
  accentDark = BlenderOrangeDark,
  secondaryAccent = BlenderCyan,
  positive = BlenderGreen,
  danger = BlenderRed,
  warning = BlenderYellow,
  textPrimary = TextPrimary,
  textSecondary = TextSecondary,
  textMuted = TextMuted,
  textOnAccent = TextOnOrange,
  isLight = false,
  isMonochrome = false
)

val MidnightSlatePalette = StudioPalette(
  darkBase = Color(0xFF0B1220),
  header = Color(0xFF101A2C),
  panelBg = Color(0xFF131D2E),
  panelSurface = Color(0xFF1A273D),
  cardBg = Color(0xFF182538),
  buttonSurface = Color(0xFF21314B),
  border = Color(0xFF334766),
  borderBright = Color(0xFF4B6891),
  accent = BlenderOrangeLight,
  accentLight = Color(0xFFFFB257),
  accentDark = Color(0xFF1A3A5F),
  secondaryAccent = BlenderCyan,
  positive = Color(0xFF4CAF50),
  danger = BlenderRed,
  warning = BlenderYellow,
  textPrimary = Color(0xFFF1F5F9),
  textSecondary = Color(0xFFB6C2D9),
  textMuted = Color(0xFF7789A8),
  textOnAccent = Color.Black,
  isLight = false,
  isMonochrome = false
)

val StudioLightPalette = StudioPalette(
  darkBase = Color(0xFFF2F4F8),
  header = Color(0xFFE6E9F0),
  panelBg = Color(0xFFFFFFFF),
  panelSurface = Color(0xFFF7F8FB),
  cardBg = Color(0xFFEDF0F5),
  buttonSurface = Color(0xFFE1E5EE),
  border = Color(0xFFB8BFCE),
  borderBright = Color(0xFF7B8191),
  accent = Color(0xFFD96B00),
  accentLight = Color(0xFFE87D0D),
  accentDark = Color(0xFFFFE2C2),
  secondaryAccent = Color(0xFF007791),
  positive = Color(0xFF2E7D32),
  danger = Color(0xFFC62828),
  warning = Color(0xFFEF6C00),
  textPrimary = Color(0xFF181A1F),
  textSecondary = Color(0xFF424754),
  textMuted = Color(0xFF6B7280),
  textOnAccent = Color.White,
  isLight = true,
  isMonochrome = false
)

val MonochromeProPalette = StudioPalette(
  darkBase = Color(0xFF000000),
  header = Color(0xFF0B0B0B),
  panelBg = Color(0xFF111111),
  panelSurface = Color(0xFF191919),
  cardBg = Color(0xFF1C1C1C),
  buttonSurface = Color(0xFF262626),
  border = Color(0xFF484848),
  borderBright = Color(0xFF8A8A8A),
  accent = Color(0xFFFFFFFF),
  accentLight = Color(0xFFE0E0E0),
  accentDark = Color(0xFF2D2D2D),
  secondaryAccent = Color(0xFFD4D4D4),
  positive = Color(0xFFE8E8E8),
  danger = Color(0xFFBDBDBD),
  warning = Color(0xFFE0E0E0),
  textPrimary = Color(0xFFFFFFFF),
  textSecondary = Color(0xFFC0C0C0),
  textMuted = Color(0xFF808080),
  textOnAccent = Color(0xFF000000),
  isLight = false,
  isMonochrome = true
)

val MonochromeWhitePalette = StudioPalette(
  darkBase = Color(0xFFFFFFFF),
  header = Color(0xFFF3F3F3),
  panelBg = Color(0xFFFFFFFF),
  panelSurface = Color(0xFFF8F8F8),
  cardBg = Color(0xFFEDEDED),
  buttonSurface = Color(0xFFE0E0E0),
  border = Color(0xFF666666),
  borderBright = Color(0xFF111111),
  accent = Color(0xFF000000),
  accentLight = Color(0xFF2B2B2B),
  accentDark = Color(0xFFDADADA),
  secondaryAccent = Color(0xFF3A3A3A),
  positive = Color(0xFF1A1A1A),
  danger = Color(0xFF222222),
  warning = Color(0xFF333333),
  textPrimary = Color(0xFF000000),
  textSecondary = Color(0xFF333333),
  textMuted = Color(0xFF666666),
  textOnAccent = Color(0xFFFFFFFF),
  isLight = true,
  isMonochrome = true
)

val LocalStudioPalette = staticCompositionLocalOf { MonochromeProPalette }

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

private val MidnightColorScheme = darkColorScheme(
  primary = BlenderOrangeLight,
  onPrimary = Color.Black,
  primaryContainer = Color(0xFF1A3A5F),
  onPrimaryContainer = TextPrimary,
  secondary = BlenderCyan,
  onSecondary = Color.Black,
  secondaryContainer = Color(0xFF182538),
  onSecondaryContainer = TextPrimary,
  tertiary = BlenderBlue,
  onTertiary = Color.White,
  background = Color(0xFF0B1220),
  onBackground = Color(0xFFF1F5F9),
  surface = Color(0xFF131D2E),
  onSurface = Color(0xFFF1F5F9),
  surfaceVariant = Color(0xFF1E2B42),
  onSurfaceVariant = Color(0xFFB6C2D9),
  outline = Color(0xFF334766),
  error = BlenderRed,
  onError = Color.White
)

private val StudioLightColorScheme = lightColorScheme(
  primary = BlenderOrange,
  onPrimary = Color.White,
  primaryContainer = Color(0xFFFFE2C2),
  onPrimaryContainer = Color(0xFF2B1600),
  secondary = Color(0xFF1565C0),
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFE3ECF7),
  onSecondaryContainer = Color(0xFF0E223B),
  tertiary = Color(0xFF00838F),
  onTertiary = Color.White,
  background = Color(0xFFF2F4F8),
  onBackground = Color(0xFF181A1F),
  surface = Color(0xFFFFFFFF),
  onSurface = Color(0xFF181A1F),
  surfaceVariant = Color(0xFFE4E7EE),
  onSurfaceVariant = Color(0xFF424754),
  outline = Color(0xFF7B8191),
  error = BlenderRed,
  onError = Color.White
)

private val MonochromeColorScheme = darkColorScheme(
  primary = Color.White,
  onPrimary = Color.Black,
  primaryContainer = Color(0xFF2D2D2D),
  onPrimaryContainer = Color.White,
  secondary = Color(0xFFD4D4D4),
  onSecondary = Color.Black,
  secondaryContainer = Color(0xFF1C1C1C),
  onSecondaryContainer = Color.White,
  tertiary = Color(0xFFB0B0B0),
  onTertiary = Color.Black,
  background = Color(0xFF000000),
  onBackground = Color.White,
  surface = Color(0xFF111111),
  onSurface = Color.White,
  surfaceVariant = Color(0xFF1C1C1C),
  onSurfaceVariant = Color(0xFFC0C0C0),
  outline = Color(0xFF484848),
  error = Color(0xFFE0E0E0),
  onError = Color.Black
)

private val MonochromeWhiteColorScheme = lightColorScheme(
  primary = Color.Black,
  onPrimary = Color.White,
  primaryContainer = Color(0xFFE0E0E0),
  onPrimaryContainer = Color.Black,
  secondary = Color(0xFF3A3A3A),
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFEDEDED),
  onSecondaryContainer = Color.Black,
  tertiary = Color(0xFF555555),
  onTertiary = Color.White,
  background = Color(0xFFFFFFFF),
  onBackground = Color.Black,
  surface = Color(0xFFF8F8F8),
  onSurface = Color.Black,
  surfaceVariant = Color(0xFFEDEDED),
  onSurfaceVariant = Color(0xFF333333),
  outline = Color(0xFF666666),
  error = Color(0xFF222222),
  onError = Color.White
)

fun studioPaletteFor(mode: AppThemeMode): StudioPalette = when (mode) {
  AppThemeMode.BLENDER_DARK -> BlenderDarkPalette
  AppThemeMode.MIDNIGHT_BLUE -> MidnightSlatePalette
  AppThemeMode.STUDIO_LIGHT -> StudioLightPalette
  AppThemeMode.MONOCHROME -> MonochromeProPalette
  AppThemeMode.MONOCHROME_WHITE -> MonochromeWhitePalette
}

@Composable
fun MyApplicationTheme(
  appThemeMode: AppThemeMode = AppThemeMode.MONOCHROME,
  content: @Composable () -> Unit,
) {
  val scheme = when (appThemeMode) {
    AppThemeMode.BLENDER_DARK -> DarkColorScheme
    AppThemeMode.MIDNIGHT_BLUE -> MidnightColorScheme
    AppThemeMode.STUDIO_LIGHT -> StudioLightColorScheme
    AppThemeMode.MONOCHROME -> MonochromeColorScheme
    AppThemeMode.MONOCHROME_WHITE -> MonochromeWhiteColorScheme
  }
  val palette = studioPaletteFor(appThemeMode)
  CompositionLocalProvider(LocalStudioPalette provides palette) {
    MaterialTheme(
      colorScheme = scheme,
      typography = Typography,
      content = content
    )
  }
}
