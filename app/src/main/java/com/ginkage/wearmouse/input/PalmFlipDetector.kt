package com.ginkage.wearmouse.input

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.util.Log
import kotlin.math.min

/**
 * Turns the wrist "palm up and back" gesture into slide controls.
 *
 * While pointing, the watch face looks up (gravity Z is about +9.8). Turning the palm up makes the
 * face look down (Z about -9.8). A quick flip and return means "next slide"; holding the palm up
 * for [HOLD_MS] before returning means "previous slide". The gravity sensor is smooth and reliable
 * even at this watch's 52 Hz limit.
 */
class PalmFlipDetector internal constructor(context: Context, private val listener: Listener) :
    SensorEventListener {

    /** Callbacks. */
    interface Listener {
        /** Cursor should stop (true) or resume (false) while the wrist is turned. */
        fun onTilt(tilted: Boolean)

        /** @param next `true` for next slide, `false` for previous. */
        fun onSlide(next: Boolean)
    }

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private var tilted = false
    private var tiltStart = 0L
    private var palmUpStart = -1L
    private var palmUpEnd = 0L
    @Volatile private var palmUpNow = false
    private var consumed = false
    private var minZ = 0f

    /** True while the palm is facing up right now. */
    internal fun isPalmUp(): Boolean = palmUpNow

    /** Another gesture used this palm-up; don't also send a slide when the hand returns. */
    internal fun consume() {
        consumed = true
    }

    internal fun start() {
        val s = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        tilted = false
        palmUpStart = -1
        if (s != null) {
            sensorManager.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    internal fun stop() {
        sensorManager.unregisterListener(this)
        if (tilted) {
            tilted = false
            listener.onTilt(false)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val z = event.values[2]
        val now = SystemClock.uptimeMillis()
        palmUpNow = tilted && z < PALM_UP_Z

        if (!tilted) {
            if (z < TILT_Z) {
                tilted = true
                tiltStart = now
                palmUpStart = -1
                consumed = false
                minZ = z
                listener.onTilt(true)
            }
            return
        }

        minZ = min(minZ, z)
        if (z < PALM_UP_Z) {
            if (palmUpStart < 0) {
                palmUpStart = now
            }
            palmUpEnd = now
        }

        if (z > BACK_Z) {
            tilted = false
            listener.onTilt(false)
            if (!consumed && palmUpStart >= 0 && now - tiltStart <= MAX_FLIP_MS + HOLD_MS * 2) {
                val next = (palmUpEnd - palmUpStart) < HOLD_MS
                Log.d(TAG, (if (next) "next" else "previous") + " slide, palm up " +
                    (palmUpEnd - palmUpStart) + " ms")
                listener.onSlide(next)
            } else {
                Log.d(TAG, "turn ignored: lowest z=" + "%.1f".format(minZ) +
                    " (needs < " + PALM_UP_Z + "), took " + (now - tiltStart) + " ms")
            }
            palmUpStart = -1
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}

    companion object {
        private const val TAG = "PalmFlip"

        /** Below this Z the watch counts as tilted away from pointing: cursor pauses. */
        private const val TILT_Z = 3f
        /** Below this Z the palm counts as facing up. */
        private const val PALM_UP_Z = -1.5f
        /** Above this Z the hand is back in pointing position. */
        private const val BACK_Z = 4f
        /** A flip that takes longer than this (start of tilt to return) is ignored. */
        private const val MAX_FLIP_MS = 3000L
        /** Holding palm up at least this long means "previous". */
        private const val HOLD_MS = 900L
    }
}
