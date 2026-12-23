package com.ynk.software.fonkywatch.ui.alarms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.LocalTime

/**
 * The time from [getCurrentTime], read again on every return to the app and, while it is visible,
 * every minute and when the phone's time or time zone changes.
 */
@Composable
internal fun rememberCurrentTime(getCurrentTime: () -> LocalTime): LocalTime {
    val context = LocalContext.current
    val currentGetCurrentTime by rememberUpdatedState(getCurrentTime)
    var time by remember { mutableStateOf(getCurrentTime()) }
    LifecycleResumeEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                time = currentGetCurrentTime()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        time = currentGetCurrentTime()
        onPauseOrDispose { context.unregisterReceiver(receiver) }
    }
    return time
}
