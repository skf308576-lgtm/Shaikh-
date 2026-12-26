package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioCrimson,
    onPrimary = StudioTextPrimary,
    primaryContainer = StudioCrimsonContainer,
    onPrimaryContainer = StudioTextPrimary,
    secondary = StudioCyan,
    onSecondary = StudioBg,
    secondaryContainer = StudioCyanContainer,
    onSecondaryContainer = StudioCyan,
    tertiary = StudioEmerald,
    onTertiary = StudioBg,
    tertiaryContainer = StudioEmeraldContainer,
    onTertiaryContainer = StudioEmerald,
    background = StudioBg,
    onBackground = StudioTextPrimary,
    surface = StudioSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = StudioBg,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHighlight,
    surfaceContainerHighest = StudioBorder,
    outline = StudioBorder,
    outlineVariant = StudioBorderSubtle,
    error = StudioError,
    onError = StudioTextPrimary,
    errorContainer = StudioErrorContainer,
    onErrorContainer = StudioError
)

private val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AIStudio13ProTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
