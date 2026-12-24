package com.ynk.software.fonkywatch.alarms

import java.time.Duration

/**
 * Tells when the user turns the phone face down, from the accelerometer's readings.
 *
 * A phone that was already face down does not count: it must first be seen in another position, and
 * again after each time. A position between the two limits is neither one nor the other.
 */
internal class FaceDownDetector {

    private var isReady = false

    /** Null while it is not face down. */
    private var faceDownSince: Long? = null

    /**
     * Returns true once each time, when the phone has been face down for [HOLD_NANOS].
     *
     * @param z the acceleration in m/s² towards the outside of the screen: about 9.8 with the screen
     * up and -9.8 with the screen down.
     * @param atNanos when it was measured. Only the differences count.
     */
    fun onReading(z: Float, atNanos: Long): Boolean {
        if (z > NOT_FACE_DOWN_ABOVE) isReady = true
        if (!isReady || z > FACE_DOWN_BELOW || z.isNaN()) {
            faceDownSince = null
            return false
        }
        val since = faceDownSince ?: atNanos.also { faceDownSince = it }
        if (atNanos - since < HOLD_NANOS) return false
        isReady = false
        faceDownSince = null
        return true
    }

    internal companion object {
        const val FACE_DOWN_BELOW = -8f
        const val NOT_FACE_DOWN_ABOVE = -5f

        /** So that a phone that only moves past that position does not count. */
        val HOLD_NANOS = Duration.ofMillis(500).toNanos()
    }
}
