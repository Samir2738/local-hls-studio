package com.local.hlsstudio.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

object StudioTheme {
    val colors: StudioColors
        @Composable
        @ReadOnlyComposable
        get() = LocalStudioColors.current
}

private fun toColorScheme(palette: StudioColors) = if (palette.isDark) {
    darkColorScheme(
        primary = palette.primary,
        onPrimary = palette.onPrimary,
        primaryContainer = palette.primaryContainer,
        onPrimaryContainer = palette.primary,
        secondary = palette.teal,
        onSecondary = palette.onPrimary,
        secondaryContainer = palette.tealContainer,
        onSecondaryContainer = palette.teal,
        tertiary = palette.warning,
        onTertiary = palette.onPrimary,
        tertiaryContainer = palette.warningContainer,
        onTertiaryContainer = palette.warning,
        error = palette.danger,
        onError = palette.onPrimary,
        errorContainer = palette.dangerContainer,
        onErrorContainer = palette.danger,
        background = palette.canvas,
        onBackground = palette.textPrimary,
        surface = palette.card,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.elevated,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.cardBorder,
    )
} else {
    lightColorScheme(
        primary = palette.primary,
        onPrimary = palette.onPrimary,
        primaryContainer = palette.primaryContainer,
        onPrimaryContainer = palette.primary,
        secondary = palette.teal,
        onSecondary = palette.onPrimary,
        secondaryContainer = palette.tealContainer,
        onSecondaryContainer = palette.teal,
        tertiary = palette.warning,
        onTertiary = palette.onPrimary,
        tertiaryContainer = palette.warningContainer,
        onTertiaryContainer = palette.warning,
        error = palette.danger,
        onError = palette.onPrimary,
        errorContainer = palette.dangerContainer,
        onErrorContainer = palette.danger,
        background = palette.canvas,
        onBackground = palette.textPrimary,
        surface = palette.card,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.elevated,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.cardBorder,
    )
}

@Composable
fun LocalHlsStudioTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkStudioColors else LightStudioColors
    CompositionLocalProvider(LocalStudioColors provides palette) {
        MaterialTheme(
            colorScheme = toColorScheme(palette),
            typography = StudioTypography,
            content = content,
        )
    }
}
