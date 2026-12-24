package com.ynk.software.fonkywatch.alarms

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log

/**
 * Calls [onFaceDown] when the user turns the phone face down, between [start] and [stop]. Without an
 * accelerometer nothing happens. Use it on the main thread, where the readings also arrive.
 *
 * With the screen off it needs a foreground service and a wake lock.
 */
internal class FaceDownListener(
    private val context: Context,
    private val onFaceDown: () -> Unit,
) : SensorEventListener {

    /** Null while it does not listen. */
    private var detector: FaceDownDetector? = null

    /** If it listens already, it goes on with what it has seen. */
    fun start() {
        if (detector != null) return
        try {
            val sensors = context.getSystemService(SensorManager::class.java) ?: return
            val sensor = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
            if (sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)) {
                detector = FaceDownDetector()
            }
        } catch (e: RuntimeException) {
            // The alarm must go on ringing without it.
            Log.w(TAG, "Could not listen to the accelerometer", e)
        }
    }

    fun stop() {
        if (detector == null) return
        detector = null
        try {
            context.getSystemService(SensorManager::class.java)?.unregisterListener(this)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not stop listening to the accelerometer", e)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val z = event.values.getOrNull(Z) ?: return
        if (detector?.onReading(z, event.timestamp) == true) onFaceDown()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val TAG = "FaceDownListener"
        const val Z = 2
    }
}
