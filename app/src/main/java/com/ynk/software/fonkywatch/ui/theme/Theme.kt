package com.ynk.software.fonkywatch.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/**
 * Error and scrim keep the Material values. The "fixed" roles do too, but they are purple, so do not
 * use them.
 */
internal val DarkColorScheme = darkColorScheme(
    primary = Green80,
    onPrimary = Green20,
    primaryContainer = Green30,
    onPrimaryContainer = Green90,
    inversePrimary = Green40,
    secondary = SoftGreen80,
    onSecondary = SoftGreen20,
    secondaryContainer = SoftGreen30,
    onSecondaryContainer = SoftGreen90,
    tertiary = Orange70,
    onTertiary = Orange20,
    tertiaryContainer = Orange30,
    onTertiaryContainer = Orange90,
    background = Grey6,
    onBackground = Grey90,
    surface = Grey6,
    onSurface = Grey90,
    surfaceVariant = Grey30,
    onSurfaceVariant = Grey80,
    surfaceTint = Green80,
    inverseSurface = Grey90,
    inverseOnSurface = Grey20,
    outline = Grey60,
    outlineVariant = Grey30,
    surfaceBright = Grey24,
    surfaceDim = Grey6,
    surfaceContainerLowest = Grey4,
    surfaceContainerLow = Grey10,
    surfaceContainer = Grey12,
    surfaceContainerHigh = Grey17,
    surfaceContainerHighest = Grey22,
)

/** Always dark, whatever the phone's mode, and without the wallpaper's colours. */
@Composable
fun FonkyWatchTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        content = content,
    )
}
