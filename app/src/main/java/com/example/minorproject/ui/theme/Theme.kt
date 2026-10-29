package com.example.minorproject.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NeuroHawkColorScheme = darkColorScheme(
    primary = ShieldGreen,
    onPrimary = Color.White,
    primaryContainer = ShieldGreenDark,
    onPrimaryContainer = TealAccent,
    secondary = TealAccent,
    onSecondary = DarkBackground,
    secondaryContainer = SurfaceVariant,
    onSecondaryContainer = TealAccent,
    tertiary = InfoBlue,
    onTertiary = Color.White,
    background = DarkBackground,
    onBackground = TextPrimary,
    surface = DarkSurface,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = TextSecondary,
    error = DangerRed,
    onError = Color.White,
    outline = DarkCardBorder,
    outlineVariant = DarkCardBorder
)

@Composable
fun ScamShieldTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NeuroHawkColorScheme,
        typography = Typography,
        content = content
    )
}

// Alias so any caller using the old function name still compiles
@Composable
fun NeuroHawkTheme(
    content: @Composable () -> Unit
) = ScamShieldTheme(content = content)