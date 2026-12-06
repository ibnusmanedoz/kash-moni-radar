package com.kashmoni.radar.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Minimal palette: near-white / near-black canvases, one accent (teal), and three signal colours.
 * Light or dark follows the phone's setting.
 */
@Immutable
data class RadarColors(
    val accent: Color,
    val positive: Color,
    val negative: Color,
    val warning: Color,
    val muted: Color,
    val subtle: Color,     // quiet fills: chips, rows, section backgrounds
    val line: Color,       // hairline dividers
)

private val LightRadar = RadarColors(
    accent = Color(0xFF0E8F84),
    positive = Color(0xFF16A34A),
    negative = Color(0xFFDC2626),
    warning = Color(0xFFB45309),
    muted = Color(0xFF6B7280),
    subtle = Color(0xFFF3F4F6),
    line = Color(0xFFE5E7EB),
)

private val DarkRadar = RadarColors(
    accent = Color(0xFF2ED3C6),
    positive = Color(0xFF4ADE80),
    negative = Color(0xFFF87171),
    warning = Color(0xFFFBBF24),
    muted = Color(0xFF9AA3AD),
    subtle = Color(0xFF161A1E),
    line = Color(0xFF262B30),
)

private val LightScheme = lightColorScheme(
    primary = LightRadar.accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7F3F0),
    onPrimaryContainer = Color(0xFF003733),
    secondary = Color(0xFF374151),
    onSecondary = Color.White,
    secondaryContainer = LightRadar.subtle,
    onSecondaryContainer = Color(0xFF111827),
    background = Color.White,
    onBackground = Color(0xFF111827),
    surface = Color.White,
    onSurface = Color(0xFF111827),
    surfaceVariant = LightRadar.subtle,
    onSurfaceVariant = LightRadar.muted,
    surfaceContainer = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainerHigh = LightRadar.subtle,
    outline = Color(0xFFD1D5DB),
    outlineVariant = LightRadar.line,
    error = LightRadar.negative,
)

private val DarkScheme = darkColorScheme(
    primary = DarkRadar.accent,
    onPrimary = Color(0xFF00201D),
    primaryContainer = Color(0xFF0F3B38),
    onPrimaryContainer = Color(0xFFB9F3EE),
    secondary = Color(0xFFD1D5DB),
    onSecondary = Color(0xFF111827),
    secondaryContainer = DarkRadar.subtle,
    onSecondaryContainer = Color(0xFFE5E7EB),
    background = Color(0xFF0B0D0F),
    onBackground = Color(0xFFE8EAED),
    surface = Color(0xFF0B0D0F),
    onSurface = Color(0xFFE8EAED),
    surfaceVariant = DarkRadar.subtle,
    onSurfaceVariant = DarkRadar.muted,
    surfaceContainer = Color(0xFF0B0D0F),
    surfaceContainerLow = Color(0xFF0B0D0F),
    surfaceContainerHigh = DarkRadar.subtle,
    outline = Color(0xFF374151),
    outlineVariant = DarkRadar.line,
    error = DarkRadar.negative,
)

val LocalRadarColors = staticCompositionLocalOf { DarkRadar }

/** Theme-aware colour accessors (so every screen works in light and dark). */
val RadarGold: Color @Composable @ReadOnlyComposable get() = LocalRadarColors.current.accent
val SignalTeal: Color @Composable @ReadOnlyComposable get() = LocalRadarColors.current.accent
val OkGreen: Color @Composable @ReadOnlyComposable get() = LocalRadarColors.current.positive
val DangerRed: Color @Composable @ReadOnlyComposable get() = LocalRadarColors.current.negative
val WarnAmber: Color @Composable @ReadOnlyComposable get() = LocalRadarColors.current.warning
val TextMid: Color @Composable @ReadOnlyComposable get() = LocalRadarColors.current.muted
val Subtle: Color @Composable @ReadOnlyComposable get() = LocalRadarColors.current.subtle
val Hairline: Color @Composable @ReadOnlyComposable get() = LocalRadarColors.current.line

/** Tabular figures for prices and indicator readouts. */
val MonoNumber = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontSize = 15.sp,
    letterSpacing = 0.sp,
)

private val RadarTypography = Typography(
    headlineSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 24.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.6.sp),
)

@Composable
fun KashMoniRadarTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalRadarColors provides if (dark) DarkRadar else LightRadar) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = RadarTypography,
            content = content,
        )
    }
}
