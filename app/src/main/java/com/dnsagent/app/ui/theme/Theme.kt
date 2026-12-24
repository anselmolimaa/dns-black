package com.dnsagent.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF050507)
val SurfaceDark = Color(0xFF0E0E12)
val SurfaceElevated = Color(0xFF17171D)
val BorderSubtle = Color(0xFF24242D)
val AccentEmerald = Color(0xFF00D6A0)
val AccentCyan = Color(0xFF38BDF8)
val AccentAmber = Color(0xFFF59E0B)
val AccentRed = Color(0xFFF87171)
val AccentPurple = Color(0xFFA78BFA)
val TextPrimary = Color(0xFFF5F5F7)
val TextSecondary = Color(0xFF9CA3AF)
val TextMuted = Color(0xFF6B7280)

private val DnsAgentColorScheme = darkColorScheme(
    primary = AccentEmerald,
    onPrimary = Color(0xFF031E17),
    primaryContainer = Color(0xFF0B2F26),
    onPrimaryContainer = AccentEmerald,
    secondary = AccentCyan,
    onSecondary = Color(0xFF051D2B),
    secondaryContainer = Color(0xFF0D2838),
    onSecondaryContainer = AccentCyan,
    tertiary = AccentPurple,
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    error = AccentRed,
    onError = Color(0xFF2A0909)
)

@Composable
fun DnsAgentTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DnsAgentColorScheme,
        content = content
    )
}
