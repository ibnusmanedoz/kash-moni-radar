package com.kashmoni.radar.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Kash Moni Radar palette - radar gold + signal teal on a deep charcoal canvas.
val RadarGold = Color(0xFFE8B84B)
val SignalTeal = Color(0xFF2ED3C6)
val RadarBg = Color(0xFF0E1418)
val RadarSurface = Color(0xFF151D22)
val RadarSurfaceHigh = Color(0xFF1C262C)
val RadarOutline = Color(0xFF2C3A42)
val TextHi = Color(0xFFE7EEF2)
val TextMid = Color(0xFF9FB1BC)
val DangerRed = Color(0xFFFF6B6B)
val WarnAmber = Color(0xFFFFB74D)
val OkGreen = Color(0xFF6BE39B)

private val RadarDarkColors = darkColorScheme(
    primary = SignalTeal,
    onPrimary = Color(0xFF04211F),
    primaryContainer = Color(0xFF0F3B38),
    onPrimaryContainer = Color(0xFFB9F3EE),
    secondary = RadarGold,
    onSecondary = Color(0xFF2A1F00),
    secondaryContainer = Color(0xFF3A2E0B),
    onSecondaryContainer = Color(0xFFFFE6A8),
    tertiary = Color(0xFF7FB2FF),
    onTertiary = Color(0xFF00182E),
    background = RadarBg,
    onBackground = TextHi,
    surface = RadarSurface,
    onSurface = TextHi,
    surfaceVariant = RadarSurfaceHigh,
    onSurfaceVariant = TextMid,
    outline = RadarOutline,
    error = DangerRed,
    onError = Color(0xFF2A0606),
)

/** Tabular figures for prices and indicator readouts. */
val MonoNumber = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontSize = 16.sp,
    letterSpacing = 0.2.sp,
)

private val RadarTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        letterSpacing = 0.1.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        letterSpacing = 0.1.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.8.sp,
    ),
)

@Composable
fun KashMoniRadarTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = RadarDarkColors, typography = RadarTypography, content = content)
}
