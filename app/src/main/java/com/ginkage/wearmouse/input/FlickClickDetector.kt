package com.ginkage.wearmouse.input

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.util.Log
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Detects a finger pinch (thumb taps index finger) from the accelerometer and reports it as a
 * click.
 *
 * A pinch sends a very short, sharp shock through the wrist. Pointing with the arm is slow and
 * smooth, so a high-pass filter removes it and leaves only the shock. A click is a high-passed
 * spike above [threshold] that is over within [MAX_SPIKE_MS].
 *
 * Every spike above [LOG_LEVEL] is logged (tag "FlickClick") so the threshold can be tuned to the
 * wearer.
 */
class FlickClickDetector(context: Context, private val listener: Listener) : SensorEventListener {

    /** Callback for detected pinches. */
    fun interface Listener {
        /** @param spikeStartMs uptime when the shock began. */
        fun onFlick(spikeStartMs: Long)
    }

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val slow = FloatArray(3)
    private var init = false

    private var spikeStart = -1L
    private var spikePeak = 0f
    private var lastClick = 0L

    fun start() {
        val s = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        init = false
        spikeStart = -1
        if (s != null) {
            sensorManager.registerListener(this, s, SensorManager.SENSOR_DELAY_FASTEST)
            Log.i(TAG, "started, sensor=" + s.name + " threshold=" + threshold)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val v = event.values
        if (!init) {
            slow[0] = v[0]
            slow[1] = v[1]
            slow[2] = v[2]
            init = true
            return
        }
        val hx = v[0] - slow[0]
        val hy = v[1] - slow[1]
        val hz = v[2] - slow[2]
        slow[0] = SLOW * slow[0] + (1 - SLOW) * v[0]
        slow[1] = SLOW * slow[1] + (1 - SLOW) * v[1]
        slow[2] = SLOW * slow[2] + (1 - SLOW) * v[2]

        val mag = sqrt(hx * hx + hy * hy + hz * hz)
        val now = SystemClock.uptimeMillis()

        if (spikeStart < 0) {
            if (mag > LOG_LEVEL) {
                spikeStart = now
                spikePeak = mag
            }
            return
        }

        spikePeak = max(spikePeak, mag)
        if (mag > LOG_LEVEL * 0.6f) {
            return // spike still going
        }
        val len = now - spikeStart
        val start = spikeStart
        spikeStart = -1

        val click = spikePeak > threshold && len <= MAX_SPIKE_MS && now - lastClick > COOLDOWN_MS
        Log.d(TAG, (if (click) "CLICK" else "spike") + " peak=" + "%.1f".format(spikePeak) +
            " ms=" + len)
        if (click) {
            lastClick = now
            listener.onFlick(start)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}

    companion object {
        private const val TAG = "FlickClick"

        /** High-passed acceleration (m/s²) that counts as a pinch. */
        @JvmField
        var threshold = 1.5f
        /** Spikes above this are logged for tuning. */
        private const val LOG_LEVEL = 1.2f
        /** A pinch shock is over quickly; longer spikes are arm movement. */
        private const val MAX_SPIKE_MS = 90L
        /** Minimum time between two clicks. */
        private const val COOLDOWN_MS = 350L
        /** Smoothing factor of the slow (low-pass) component that is removed. */
        private const val SLOW = 0.85f
    }
}
