package com.ynk.software.fonkywatch

import android.app.UiModeManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.AppStyle
import com.ynk.software.fonkywatch.data.RoomAlarmRepository
import com.ynk.software.fonkywatch.ui.AppViewModel
import com.ynk.software.fonkywatch.ui.FonkyWatchApp
import com.ynk.software.fonkywatch.ui.isDark
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** An `AppCompatActivity` because the language of the app cannot be changed without it. */
class MainActivity : AppCompatActivity() {

    private val viewModel: AppViewModel by viewModels { AppViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Follows the phone until the style is known.
        enableEdgeToEdge()
        // Closing the app by force clears its alarms, and a restored backup has none scheduled.
        lifecycleScope.launch(Dispatchers.Default) {
            RoomAlarmRepository.create(applicationContext).rescheduleAll()
        }
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            // Nothing is shown until the settings are known, or the wrong colours would flash.
            settings?.let { StyledApp(it) }
        }
    }

    @Composable
    private fun StyledApp(settings: AppSettings) {
        val style = settings.style
        val isDark = style.isDark(isPhoneDark = isSystemInDarkTheme())
        LaunchedEffect(style) { matchNextStartupWindow(style) }
        FonkyWatchTheme(isDark = isDark) {
            val background = MaterialTheme.colorScheme.background.toArgb()
            // After any configuration change, enableEdgeToEdge applies the style of its first call
            // again. So the configuration is a key, to replace that style once more.
            LaunchedEffect(isDark, LocalConfiguration.current) { setWindowColors(isDark, background) }
            FonkyWatchApp(settings = settings)
        }
    }

    /** The activity handles uiMode changes, so the system does not load the window's colours again. */
    private fun setWindowColors(isDark: Boolean, background: Int) {
        val barStyle = if (isDark) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, NAVIGATION_BAR_SCRIM)
        }
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        window.setBackgroundDrawable(background.toDrawable())
    }

    /** Tells the system the style, for the window that it shows while the app opens. */
    private fun matchNextStartupWindow(style: AppStyle) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        getSystemService(UiModeManager::class.java).setApplicationNightMode(
            when (style) {
                // For an app, unlike for the phone, this removes its own mode: it follows the phone.
                AppStyle.PHONE -> UiModeManager.MODE_NIGHT_AUTO
                AppStyle.LIGHT -> UiModeManager.MODE_NIGHT_NO
                AppStyle.DARK -> UiModeManager.MODE_NIGHT_YES
            },
        )
    }

    private companion object {
        /** Below API 26 the icons of the navigation bar are always light, so they need a dark bar. */
        val NAVIGATION_BAR_SCRIM = Color.argb(0x80, 0x1B, 0x1B, 0x1B)
    }
}
