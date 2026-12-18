package com.noxproject.noxdiet.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** Builds the Material 3 color scheme from the active [NoxColors] palette. Dynamic color is never used. */
private fun noxColorScheme(p: NoxPalette): ColorScheme {
    val base = if (p.isLight) lightColorScheme() else darkColorScheme()
    val onAccent = if (p.isLight) p.surfaceRaised else p.background
    return base.copy(
        primary = p.energy, onPrimary = onAccent,
        primaryContainer = p.energyDeep, onPrimaryContainer = onAccent,
        secondary = p.protein, onSecondary = onAccent,
        secondaryContainer = p.proteinDeep, onSecondaryContainer = p.textPrimary,
        tertiary = p.carbs, onTertiary = onAccent,
        tertiaryContainer = p.carbsDeep, onTertiaryContainer = p.textPrimary,
        background = p.background, onBackground = p.textPrimary,
        surface = p.surface, onSurface = p.textPrimary,
        surfaceVariant = p.surfaceRaised, onSurfaceVariant = p.textSecondary,
        surfaceTint = p.surface,
        surfaceContainerLowest = p.background,
        surfaceContainerLow = p.surface, surfaceContainer = p.surface,
        surfaceContainerHigh = p.surfaceRaised, surfaceContainerHighest = p.surfaceRaised,
        outline = p.border, outlineVariant = p.border,
        error = p.fat, onError = onAccent,
        errorContainer = p.fatDeep, onErrorContainer = p.textPrimary
    )
}

@Composable
fun NoxDietTheme(content: @Composable () -> Unit) {
    val palette = NoxColors.palette
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = palette.isLight
                controller.isAppearanceLightNavigationBars = palette.isLight
            }
        }
    }
    MaterialTheme(
        colorScheme = noxColorScheme(palette),
        typography = NoxTypography,
        content = content
    )
}
