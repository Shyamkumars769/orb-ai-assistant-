package com.orb.assistant.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val OrbDarkColorScheme = darkColorScheme(
    primary = OrbPrimaryStart,
    onPrimary = OrbOnPrimary,
    primaryContainer = OrbPrimaryMid,
    onPrimaryContainer = OrbOnPrimary,
    secondary = OrbPrimaryEnd,
    onSecondary = OrbOnPrimary,
    secondaryContainer = OrbPrimaryMid,
    onSecondaryContainer = OrbOnPrimary,
    tertiary = OrbAccentGreen,
    onTertiary = OrbOnPrimary,
    background = BackgroundDark,
    onBackground = OrbOnSurface,
    surface = OrbSurface,
    onSurface = OrbOnSurface,
    surfaceVariant = OrbSurfaceVariant,
    onSurfaceVariant = OrbOnSurfaceVariant,
    error = OrbAccentRed,
    onError = OrbOnPrimary,
    outline = Divider,
    outlineVariant = Divider.copy(alpha = 0.5f),
    scrim = Color.Black.copy(alpha = 0.5f)
)

@Composable
fun OrbTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Orb is dark-first; we always use the dark scheme for consistency with the floating orb.
    MaterialTheme(
        colorScheme = OrbDarkColorScheme,
        typography = OrbTypography,
        shapes = OrbShapes,
        content = content
    )
}
