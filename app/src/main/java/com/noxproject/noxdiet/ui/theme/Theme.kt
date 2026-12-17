package com.noxproject.noxdiet.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/**
 * Dark-only Material 3 color scheme built from [NoxColors].
 * Dynamic color (Material You) is deliberately NOT used so the system can never tint the app.
 */
private val NoxColorScheme = darkColorScheme(
    primary = NoxColors.Energy,
    onPrimary = NoxColors.Background,
    primaryContainer = NoxColors.EnergyDeep,
    onPrimaryContainer = NoxColors.Background,
    secondary = NoxColors.Protein,
    onSecondary = NoxColors.Background,
    secondaryContainer = NoxColors.ProteinDeep,
    onSecondaryContainer = NoxColors.TextPrimary,
    tertiary = NoxColors.Carbs,
    onTertiary = NoxColors.Background,
    tertiaryContainer = NoxColors.CarbsDeep,
    onTertiaryContainer = NoxColors.TextPrimary,
    background = NoxColors.Background,
    onBackground = NoxColors.TextPrimary,
    surface = NoxColors.Surface,
    onSurface = NoxColors.TextPrimary,
    surfaceVariant = NoxColors.SurfaceRaised,
    onSurfaceVariant = NoxColors.TextSecondary,
    surfaceTint = NoxColors.Surface,
    surfaceContainerLowest = NoxColors.Background,
    surfaceContainerLow = NoxColors.Surface,
    surfaceContainer = NoxColors.Surface,
    surfaceContainerHigh = NoxColors.SurfaceRaised,
    surfaceContainerHighest = NoxColors.SurfaceRaised,
    outline = NoxColors.Border,
    outlineVariant = NoxColors.Border,
    error = NoxColors.Fat,
    onError = NoxColors.Background,
    errorContainer = NoxColors.FatDeep,
    onErrorContainer = NoxColors.TextPrimary,
)

@Composable
fun NoxDietTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NoxColorScheme,
        typography = NoxTypography,
        content = content
    )
}
