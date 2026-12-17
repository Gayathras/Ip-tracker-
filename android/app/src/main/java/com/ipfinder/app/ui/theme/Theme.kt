package com.ipfinder.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val LightSurfaceBg = Color(0xFFF7F8FA)
val LightCardBg = Color(0xFFFFFFFF)
val LightInk = Color(0xFF111318)
val LightMuted = Color(0xFF64748B)
val LightDivider = Color(0xFFE5E7EB)

val DarkSurfaceBg = Color(0xFF0E1015)
val DarkCardBg = Color(0xFF161922)
val DarkInk = Color(0xFFF1F3F7)
val DarkMuted = Color(0xFF94A3B8)
val DarkDivider = Color(0xFF262B38)

val GreenLatency = Color(0xFF10B981)
val AmberLatency = Color(0xFFF59E0B)
val RedLatency = Color(0xFFEF4444)

private val LightColors = lightColorScheme(
    primary = Color(0xFF111111),
    onPrimary = Color.White,
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6E9EF),
    onSecondaryContainer = LightInk,
    background = LightSurfaceBg,
    onBackground = LightInk,
    surface = LightCardBg,
    onSurface = LightInk,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = LightMuted,
    surfaceContainerLowest = LightCardBg,
    surfaceContainerLow = LightCardBg,
    surfaceContainer = LightCardBg,
    surfaceContainerHigh = LightCardBg,
    surfaceContainerHighest = LightCardBg,
    surfaceTint = Color.Transparent,
    outline = LightDivider,
    outlineVariant = LightDivider
)

private val DarkColors = darkColorScheme(
    primary = Color.White,
    onPrimary = Color(0xFF111111),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0E1015),
    secondaryContainer = Color(0xFF242938),
    onSecondaryContainer = DarkInk,
    background = DarkSurfaceBg,
    onBackground = DarkInk,
    surface = DarkCardBg,
    onSurface = DarkInk,
    surfaceVariant = Color(0xFF1E222E),
    onSurfaceVariant = DarkMuted,
    surfaceContainerLowest = DarkSurfaceBg,
    surfaceContainerLow = DarkCardBg,
    surfaceContainer = DarkCardBg,
    surfaceContainerHigh = DarkCardBg,
    surfaceContainerHighest = Color(0xFF1E222E),
    surfaceTint = Color.Transparent,
    outline = DarkDivider,
    outlineVariant = DarkDivider
)

val MonoTextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum"
)

fun latencyColor(ms: Float?): Color {
    if (ms == null) return Color(0xFF94A3B8)
    return when {
        ms < 80f -> GreenLatency
        ms <= 180f -> AmberLatency
        else -> RedLatency
    }
}

@Composable
fun IPFinderTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
