package com.ginkage.wearmouse.input

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.io.IOException
import kotlin.math.min

/**
 * Detects a finger pinch with the trained [PinchModel].
 *
 * Accelerometer and gyroscope are resampled to a 50 Hz grid (as in training). Every 0.1 s the last
 * 0.64 s are scored; a score above [THRESHOLD] is a pinch. The pinch is in the middle of the
 * window, so a click comes about 0.3 s after the fingers touch.
 */
class PinchDetector(context: Context, private val listener: FlickClickDetector.Listener) :
    SensorEventListener {

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val main = Handler(Looper.getMainLooper())
    private var model: PinchModel? = null
    private var thread: HandlerThread? = null

    // Raw samples (ms, x, y, z) per sensor, ring buffers.
    private val acc = Array(RAW) { DoubleArray(4) }
    private val gyr = Array(RAW) { DoubleArray(4) }
    private var accN = 0
    private var gyrN = 0

    // 50 Hz samples: acc xyz + gyro xyz.
    private val grid = Array(RING) { DoubleArray(6) }
    private var gridN = 0
    private var nextGrid = -1.0
    private var lastFire = 0L
    private val seg = Array(PinchModel.W) { DoubleArray(PinchModel.CH) }

    init {
        try {
            context.assets.open("pinch_model.bin").use { model = PinchModel(it) }
        } catch (e: IOException) {
            Log.e(TAG, "no pinch model", e)
        }
    }

    fun start() {
        if (model == null || thread != null) {
            return
        }
        accN = 0
        gyrN = 0
        gridN = 0
        nextGrid = -1.0
        val t = HandlerThread("pinch")
        thread = t
        t.start()
        val h = Handler(t.looper)
        sensorManager.registerListener(
            this,
            sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER),
            SensorManager.SENSOR_DELAY_FASTEST,
            h,
        )
        sensorManager.registerListener(
            this,
            sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE),
            SensorManager.SENSOR_DELAY_FASTEST,
            h,
        )
        Log.i(TAG, "started, threshold=$THRESHOLD")
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        thread?.quitSafely()
        thread = null
    }

    override fun onSensorChanged(e: SensorEvent) {
        val t = e.timestamp / 1e6
        if (e.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            put(acc, accN++, t, e.values)
        } else {
            put(gyr, gyrN++, t, e.values)
        }
        if (accN < 2 || gyrN < 2) {
            return
        }
        val newest = min(acc[(accN - 1) % RAW][0], gyr[(gyrN - 1) % RAW][0])
        if (nextGrid < 0) {
            nextGrid = newest
        }
        while (nextGrid <= newest) {
            val g = grid[gridN % RING]
            if (!interp(acc, accN, nextGrid, g, 0) || !interp(gyr, gyrN, nextGrid, g, 3)) {
                nextGrid = newest // fell too far behind; restart the grid
                break
            }
            gridN++
            nextGrid += GRID_MS
            if (gridN > PinchModel.W + 1 && gridN % STEP == 0) {
                score(nextGrid - GRID_MS)
            }
        }
    }

    private fun score(newestMs: Double) {
        val m = model ?: return
        val w = PinchModel.W
        for (i in 0 until w) {
            val cur = grid[(gridN - w + i) % RING]
            val prev = grid[(gridN - w + i - 1) % RING]
            val s = seg[i]
            for (c in 0 until 6) {
                s[c] = cur[c]
                s[6 + c] = cur[c] - prev[c]
            }
        }
        val p = m.probability(seg)
        if (p > 0.4) {
            Log.d(TAG, "score " + "%.2f".format(p))
        }
        // Centre of the window, converted from sensor time to uptime.
        val centre = newestMs - (w / 2) * GRID_MS
        val ageMs = (SystemClock.elapsedRealtimeNanos() / 1e6 - centre).toLong()
        val start = SystemClock.uptimeMillis() - ageMs
        if (p >= THRESHOLD && start - lastFire > COOLDOWN_MS) {
            lastFire = start
            Log.d(TAG, "PINCH " + "%.2f".format(p))
            main.post { listener.onFlick(start) }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}

    companion object {
        private const val TAG = "Pinch"
        /** Score needed for a click; higher = fewer false clicks, more missed pinches. */
        const val THRESHOLD = 0.7
        private const val COOLDOWN_MS = 400L
        private const val STEP = 5
        private const val GRID_MS = 20L
        private const val RAW = 64
        private const val RING = 64

        private fun put(buf: Array<DoubleArray>, n: Int, t: Double, v: FloatArray) {
            val r = buf[n % RAW]
            r[0] = t
            r[1] = v[0].toDouble()
            r[2] = v[1].toDouble()
            r[3] = v[2].toDouble()
        }

        /** Linear interpolation of a ring buffer at time t into out[off..off+2]. */
        private fun interp(
            buf: Array<DoubleArray>,
            n: Int,
            t: Double,
            out: DoubleArray,
            off: Int,
        ): Boolean {
            var k = n - 1
            while (k > n - RAW && k > 0) {
                val b = buf[k % RAW]
                val a = buf[(k - 1) % RAW]
                if (a[0] <= t && t <= b[0]) {
                    val w = if (b[0] > a[0]) (t - a[0]) / (b[0] - a[0]) else 0.0
                    for (c in 0 until 3) out[off + c] = a[1 + c] + w * (b[1 + c] - a[1 + c])
                    return true
                }
                k--
            }
            return false
        }
    }
}
