package com.ynk.software.fonkywatch.alarms

import android.content.BroadcastReceiver
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Runs [block] off the main thread and keeps the broadcast open until it ends. It must be quick:
 * Android allows a receiver about 10 seconds. Call it only once per broadcast.
 */
internal fun BroadcastReceiver.runAsync(tag: String, block: suspend () -> Unit) {
    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.Default).launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The next reboot, update or start of the app schedules every alarm again.
            Log.e(tag, "Could not handle the broadcast", e)
        } finally {
            pendingResult.finish()
        }
    }
}
