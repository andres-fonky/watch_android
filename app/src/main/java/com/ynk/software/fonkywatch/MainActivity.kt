package com.ynk.software.fonkywatch

import android.app.UiModeManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.ynk.software.fonkywatch.alarms.RingingService
import com.ynk.software.fonkywatch.alarms.restoreAlarms
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.AppStart
import com.ynk.software.fonkywatch.data.AppStyle
import com.ynk.software.fonkywatch.data.RoomAlarmRepository
import com.ynk.software.fonkywatch.data.deleteUnusedSounds
import com.ynk.software.fonkywatch.ui.AppViewModel
import com.ynk.software.fonkywatch.ui.FonkyWatchApp
import com.ynk.software.fonkywatch.ui.StyledWindow
import com.ynk.software.fonkywatch.ui.ringing.RingingActivity
import com.ynk.software.fonkywatch.ui.ringing.ringsToOpen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/** An `AppCompatActivity` because the language of the app cannot be changed without it. */
class MainActivity : AppCompatActivity() {

    private val viewModel: AppViewModel by viewModels { AppViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Follows the phone until the style is known.
        enableEdgeToEdge()
        // Closing the app by force clears its alarms, and a restored backup has none scheduled.
        val rescheduling = lifecycleScope.launch(Dispatchers.Default) {
            restoreAlarms(applicationContext)
        }
        showRingingAlarms(rescheduling)
        deleteUnusedSoundsOnce(savedInstanceState)
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            // Nothing is shown until the settings are known, or the wrong colours would flash.
            settings?.let { StyledApp(it) }
        }
    }

    /**
     * Opens the ringing screen on every return to the app while an alarm rings, and when one starts
     * to ring with the app open. If the phone blocks the notifications, nothing else shows it.
     */
    private fun showRingingAlarms(rescheduling: Job) {
        val ringingAlarms = RoomAlarmRepository.create(applicationContext).getRingingAlarmsStream()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // If the ringing screen is still there, the user has just left it, usually with
                // Back. After turning the phone, this activity is a new one but not a return.
                val isReturn = !RingingActivity.isStarted && lastNonConfigurationInstance == null
                // It rings again the alarms that were cut off, so before it they do not count.
                rescheduling.join()
                val unknownRings = RingingService.isRingingWithoutStore
                    .drop(if (isReturn) 0 else 1).filter { it }
                merge(ringingAlarms.ringsToOpen(isReturn), unknownRings).collect {
                    startActivity(Intent(this@MainActivity, RingingActivity::class.java))
                }
            }
        }
    }

    /**
     * Only for the first activity of the process, and not if it comes back with its state: later, an
     * alarm that is being edited or that can be restored may have a sound that is not stored yet.
     */
    private fun deleteUnusedSoundsOnce(savedInstanceState: Bundle?) {
        if (!appStart.isFresh(hasSavedState = savedInstanceState != null)) return
        lifecycleScope.launch(Dispatchers.Default) { deleteUnusedSounds(applicationContext) }
    }

    @Composable
    private fun StyledApp(settings: AppSettings) {
        LaunchedEffect(settings.style) { matchNextStartupWindow(settings.style) }
        StyledWindow(style = settings.style) { FonkyWatchApp(settings = settings) }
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
        /** For the whole process. */
        val appStart = AppStart()
    }
}
