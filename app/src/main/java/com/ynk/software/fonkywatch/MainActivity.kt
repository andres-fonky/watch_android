package com.ynk.software.fonkywatch

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ynk.software.fonkywatch.ui.FonkyWatchApp
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always dark, so the icons of the bars must be light also in the phone's light mode.
        val barStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        setContent {
            FonkyWatchTheme {
                FonkyWatchApp()
            }
        }
    }
}
