package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val PulseBandDarkColorScheme = darkColorScheme(
    primary = AmberAccent,
    onPrimary = ObsidianBg,
    primaryContainer = AmberContainer,
    onPrimaryContainer = AmberGlow,
    secondary = EmeraldConnected,
    onSecondary = ObsidianBg,
    tertiary = CrimsonAlert,
    onTertiary = TextPrimary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianBorder,
    outlineVariant = ObsidianHairline,
    error = CrimsonAlert,
    onError = TextPrimary
)

@Composable
fun PulseBandTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PulseBandDarkColorScheme,
        typography = Typography,
        content = content
    )
}

// Compatibility alias for existing tests
@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    PulseBandTheme(content = content)
}
