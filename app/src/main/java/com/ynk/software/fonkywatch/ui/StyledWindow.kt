package com.ynk.software.fonkywatch.ui

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.graphics.drawable.toDrawable
import com.ynk.software.fonkywatch.data.AppStyle
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme

/** Shows [content] with the theme of [style], and gives the activity's window the same colours. */
@Composable
internal fun ComponentActivity.StyledWindow(style: AppStyle, content: @Composable () -> Unit) {
    val isDark = style.isDark(isPhoneDark = isSystemInDarkTheme())
    FonkyWatchTheme(isDark = isDark) {
        val background = MaterialTheme.colorScheme.background.toArgb()
        // After any configuration change, enableEdgeToEdge applies the style of its first call
        // again. So the configuration is a key, to replace that style once more.
        LaunchedEffect(isDark, LocalConfiguration.current) { setWindowColors(isDark, background) }
        content()
    }
}

/** The activities handle uiMode changes, so the system does not load the window's colours again. */
private fun ComponentActivity.setWindowColors(isDark: Boolean, background: Int) {
    val barStyle = if (isDark) {
        SystemBarStyle.dark(Color.TRANSPARENT)
    } else {
        SystemBarStyle.light(Color.TRANSPARENT, NAVIGATION_BAR_SCRIM)
    }
    enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
    window.setBackgroundDrawable(background.toDrawable())
}

/** Below API 26 the icons of the navigation bar are always light, so they need a dark bar. */
private val NAVIGATION_BAR_SCRIM = Color.argb(0x80, 0x1B, 0x1B, 0x1B)
