package com.velkchor.rustify.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ObsidianBg = Color(0xFF0A0B0F)
val GlassSurface = Color(0xFF14161D)
val GlassSurfaceElevated = Color(0xFF1D202A)
val GlassBorder = Color.White.copy(alpha = 0.09f)
val GlassHighlight = Color.White.copy(alpha = 0.05f)
val EmeraldAccent = Color(0xFF1DB954)
val EmeraldSoft = Color(0xFF22D462)
val TextPrimary = Color(0xFFF5F6FA)
val TextSecondary = Color(0xFF9EA4B8)
val ErrorCoral = Color(0xFFFF6B6B)

private val RustifyColorScheme = darkColorScheme(
    primary = EmeraldAccent,
    onPrimary = Color(0xFF06160B),
    secondary = EmeraldSoft,
    onSecondary = Color(0xFF06160B),
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = GlassSurface,
    onSurface = TextPrimary,
    surfaceVariant = GlassSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    error = ErrorCoral,
    onError = Color.Black,
    outline = GlassBorder,
)

fun spotifyColorOrDefault(raw: Long?, fallback: Color = EmeraldAccent): Color {
    if (raw == null) return fallback
    val rgb = (raw and 0x00FFFFFFL).toInt()
    if (rgb == 0) return fallback
    return Color(0xFF000000.toInt() or rgb)
}

@Composable
fun RustifyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RustifyColorScheme,
        content = content,
    )
}
