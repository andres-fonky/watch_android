package com.ynk.software.fonkywatch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ynk.software.fonkywatch.ui.FonkyWatchApp
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FonkyWatchTheme {
                FonkyWatchApp()
            }
        }
    }
}
