package com.ynk.software.fonkywatch.alarms

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import androidx.annotation.VisibleForTesting

/** Covers the time between Android sending an alarm and [RingingService] ringing it. */
internal object RingHandover {

    /** Longer than Android takes to start the service, or to give up. */
    private const val MAX_MILLIS = 10_000L
    private const val WAKE_LOCK_TAG = "fonkywatch:handover"

    private val handovers = mutableSetOf<Handover>()

    /** Whether this process is ringing the stored alarms, or about to. */
    val isRinging: Boolean
        get() = RingingService.isRunning || synchronized(handovers) { handovers.any { it.isCurrent() } }

    /**
     * Keeps the phone awake and [isRinging] true for some seconds. Call it before an alarm is stored
     * as ringing. If the service does not start, end it. If it does, let it run out.
     */
    fun begin(context: Context): Handover {
        val wakeLock = context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
        wakeLock.acquire(MAX_MILLIS)
        val handover = Handover(wakeLock, endsAt = SystemClock.elapsedRealtime() + MAX_MILLIS)
        synchronized(handovers) {
            handovers.removeAll { !it.isCurrent() }
            handovers += handover
        }
        return handover
    }

    @VisibleForTesting
    fun reset() = synchronized(handovers) { handovers.clear() }

    class Handover(private val wakeLock: PowerManager.WakeLock, private val endsAt: Long) {

        fun isCurrent(): Boolean = SystemClock.elapsedRealtime() < endsAt

        fun end() {
            synchronized(handovers) { handovers -= this }
            if (wakeLock.isHeld) wakeLock.release()
        }
    }
}
