package com.ynk.software.fonkywatch.ui.ringing

import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.ynk.software.fonkywatch.alarms.RingActionReceiver
import com.ynk.software.fonkywatch.ui.StyledWindow
import com.ynk.software.fonkywatch.ui.alarms.is24Hour
import com.ynk.software.fonkywatch.ui.alarms.isPhone24Hour
import com.ynk.software.fonkywatch.ui.alarms.rememberCurrentTime
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The screen of the ringing alarms, also over the lock screen, which stays locked. It only shows
 * them: leaving it with Back stops nothing, and the notification stays.
 *
 * An `AppCompatActivity` because without it the language chosen in the app is not applied.
 */
class RingingActivity : AppCompatActivity() {

    private val viewModel: RingingViewModel by viewModels { RingingViewModel.Factory }
    private val volumeKeys = VolumeKeys()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        volumeControlStream = AudioManager.STREAM_ALARM
        // Follows the phone until the style is known.
        enableEdgeToEdge()
        lifecycleScope.launch {
            viewModel.uiState.first { it.isOver }
            finishAndRemoveTask()
        }
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            // Nothing is shown until the settings are known, or the wrong colours would flash.
            if (uiState.isLoading) return@setContent
            StyledWindow(style = uiState.settings.style) {
                RingingScreen(
                    alarms = uiState.alarms,
                    now = rememberCurrentTime(LocalTime::now),
                    is24Hour = uiState.settings.alarmsTimeFormat
                        .is24Hour(isPhone24Hour = isPhone24Hour(this)),
                    canSnooze = uiState.canSnooze,
                    onSnooze = ::snooze,
                    onStop = ::stop,
                )
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode !in VOLUME_KEY_CODES) return super.dispatchKeyEvent(event)
        val result = volumeKeys.onKey(
            keyCode = event.keyCode,
            isDown = event.action == KeyEvent.ACTION_DOWN,
            repeatCount = event.repeatCount,
            action = viewModel.uiState.value.volumeKeyAction,
        )
        when (result) {
            VolumeKeyResult.PHONE -> return super.dispatchKeyEvent(event)
            VolumeKeyResult.SNOOZE -> snooze()
            VolumeKeyResult.STOP -> stop()
            VolumeKeyResult.IGNORE -> Unit
        }
        return true
    }

    private fun snooze() = sendBroadcast(RingActionReceiver.snoozeIntent(this))

    private fun stop() = sendBroadcast(RingActionReceiver.stopIntent(this))

    override fun onStart() {
        super.onStart()
        isStarted = true
    }

    override fun onStop() {
        super.onStop()
        isStarted = false
    }

    private fun showOverLockScreen() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }

    companion object {
        private val VOLUME_KEY_CODES =
            setOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN)

        /**
         * Whether this screen is started. When Back uncovers another activity, Android starts that
         * one before it stops this one, so there it is still true. Only for the main thread.
         */
        var isStarted = false
            private set
    }
}
