package com.local.hlsstudio.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val StudioDarkScheme = darkColorScheme(
    primary = StudioCyan,
    onPrimary = StudioCyanText,
    primaryContainer = StudioCyanDim,
    onPrimaryContainer = StudioCyan,
    secondary = StudioEmerald,
    onSecondary = StudioCyanText,
    secondaryContainer = StudioEmeraldDim,
    onSecondaryContainer = StudioEmerald,
    tertiary = StudioAmber,
    onTertiary = StudioCyanText,
    tertiaryContainer = StudioAmberDim,
    onTertiaryContainer = StudioAmber,
    error = StudioCoral,
    onError = StudioTextPrimary,
    errorContainer = StudioCoralDim,
    onErrorContainer = StudioCoral,
    background = StudioBackground,
    onBackground = StudioTextPrimary,
    surface = StudioSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = StudioTextSecondary,
    outline = StudioBorder,
)

@Composable
fun LocalHlsStudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioDarkScheme,
        typography = StudioTypography,
        content = content,
    )
}
