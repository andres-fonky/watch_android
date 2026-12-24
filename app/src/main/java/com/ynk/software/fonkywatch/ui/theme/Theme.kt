package com.ynk.software.fonkywatch.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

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

/**
 * Sets the same roles as [DarkColorScheme]. The orange is as bright as there, with dark text,
 * because an orange dark enough for white text looks brown.
 */
internal val LightColorScheme = lightColorScheme(
    primary = Green40,
    onPrimary = Color.White,
    primaryContainer = Green90,
    onPrimaryContainer = Green20,
    inversePrimary = Green80,
    secondary = SoftGreen40,
    onSecondary = Color.White,
    secondaryContainer = SoftGreen90,
    onSecondaryContainer = SoftGreen20,
    tertiary = Orange70,
    onTertiary = Orange20,
    tertiaryContainer = Orange90,
    onTertiaryContainer = Orange30,
    background = Grey98,
    onBackground = Grey10,
    surface = Grey98,
    onSurface = Grey10,
    surfaceVariant = Grey90,
    onSurfaceVariant = Grey30,
    surfaceTint = Green40,
    inverseSurface = Grey20,
    inverseOnSurface = Grey95,
    outline = Grey50,
    outlineVariant = Grey80,
    surfaceBright = Grey98,
    surfaceDim = Grey87,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Grey96,
    surfaceContainer = Grey94,
    surfaceContainerHigh = Grey92,
    surfaceContainerHighest = Grey90,
)

/** The app's colours, never the wallpaper's. Follows the phone's mode unless [isDark] is given. */
@Composable
fun FonkyWatchTheme(
    isDark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (isDark) DarkColorScheme else LightColorScheme,
        typography = Typography,
        content = content,
    )
}
