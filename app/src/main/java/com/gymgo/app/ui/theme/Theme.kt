package com.gymgo.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import com.gymgo.app.data.prefs.AppThemeMode

private fun GymGoColors.toMaterialColorScheme() = if (isDark) {
    darkColorScheme(
        primary = accentGreen,
        onPrimary = onAccentGreen,
        primaryContainer = accentGreenContainer,
        onPrimaryContainer = accentGreen,
        secondary = accentBlue,
        onSecondary = onAccentBlue,
        secondaryContainer = accentBlueContainer,
        onSecondaryContainer = accentBlue,
        tertiary = accentAmber,
        onTertiary = bg,
        tertiaryContainer = accentAmberContainer,
        onTertiaryContainer = accentAmber,
        error = dangerRed,
        onError = onDangerRed,
        errorContainer = dangerRedContainer,
        onErrorContainer = dangerRed,
        background = bg,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = textSecondary,
        surfaceContainerLowest = bg,
        surfaceContainerLow = surface,
        surfaceContainer = surfaceElevated,
        surfaceContainerHigh = surfaceHighest,
        surfaceContainerHighest = surfaceHighest,
        outline = outlineSubtle,
        outlineVariant = outlineStrong
    )
} else {
    lightColorScheme(
        primary = accentGreen,
        onPrimary = onAccentGreen,
        primaryContainer = accentGreenContainer,
        onPrimaryContainer = accentGreen,
        secondary = accentBlue,
        onSecondary = onAccentBlue,
        secondaryContainer = accentBlueContainer,
        onSecondaryContainer = accentBlue,
        tertiary = accentAmber,
        onTertiary = onAccentGreen,
        tertiaryContainer = accentAmberContainer,
        onTertiaryContainer = accentAmber,
        error = dangerRed,
        onError = onDangerRed,
        errorContainer = dangerRedContainer,
        onErrorContainer = dangerRed,
        background = bg,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = textSecondary,
        surfaceContainerLowest = bg,
        surfaceContainerLow = surface,
        surfaceContainer = surfaceElevated,
        surfaceContainerHigh = surfaceHighest,
        surfaceContainerHighest = surfaceHighest,
        outline = outlineSubtle,
        outlineVariant = outlineStrong
    )
}

object GymGoTheme {
    val colors: GymGoColors
        @Composable
        @ReadOnlyComposable
        get() = LocalGymGoColors.current
}

@Composable
fun isDarkThemeFor(mode: AppThemeMode): Boolean = when (mode) {
    AppThemeMode.DARK -> true
    AppThemeMode.LIGHT -> false
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun GymGoTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkGymGoColors else LightGymGoColors
    CompositionLocalProvider(LocalGymGoColors provides palette) {
        MaterialTheme(
            colorScheme = palette.toMaterialColorScheme(),
            typography = GymGoTypography,
            content = content
        )
    }
}
