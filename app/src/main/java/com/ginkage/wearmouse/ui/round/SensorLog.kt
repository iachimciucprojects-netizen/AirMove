package com.ginkage.wearmouse.ui.round

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.io.IOException

/**
 * Writes raw motion sensors to files/<prefix>_N.csv for training a pinch detector.
 *
 * Rows: `ms,type,x,y,z` for sensors (type = Android sensor type number) and `ms,LABEL,n,0,0` for
 * markers such as CUE, DETECT, OK, FALSE, MISS. Times are milliseconds since boot, the same clock
 * for both.
 */
internal class SensorLog(context: Context) : SensorEventListener {

    private val sm: SensorManager? = context.getSystemService(SensorManager::class.java)
    private var out: BufferedWriter? = null
    private var file: File? = null

    /** Opens the next free files/prefix_N.csv and starts recording. Returns false on error. */
    fun start(context: Context, prefix: String): Boolean {
        try {
            val dir = context.filesDir
            var n = 1
            while (File(dir, "${prefix}_$n.csv").exists()) {
                n++
            }
            val f = File(dir, "${prefix}_$n.csv")
            file = f
            val w = BufferedWriter(FileWriter(f))
            out = w
            w.write("# $prefix\n")
        } catch (e: IOException) {
            return false
        }
        for (t in TYPES) {
            val s = sm?.getDefaultSensor(t) ?: continue
            sm.registerListener(this, s, SensorManager.SENSOR_DELAY_FASTEST)
        }
        return true
    }

    @Synchronized
    fun mark(label: String, n: Int) {
        val w = out ?: return
        try {
            w.write("${SystemClock.elapsedRealtime()},$label,$n,0,0\n")
        } catch (ignored: IOException) {
        }
    }

    @Synchronized
    fun stop() {
        sm?.unregisterListener(this)
        out?.let {
            try {
                it.close()
            } catch (ignored: IOException) {
            }
            out = null
        }
    }

    /** Stops and deletes the file: for recordings left before the end. */
    @Synchronized
    fun discard() {
        stop()
        file?.delete()
        file = null
    }

    @Synchronized
    override fun onSensorChanged(e: SensorEvent) {
        val w = out ?: return
        try {
            w.write(
                "${e.timestamp / 1_000_000},${e.sensor.type}," +
                    "${e.values[0]},${e.values[1]},${e.values[2]}\n"
            )
        } catch (ignored: IOException) {
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}

    companion object {
        private val TYPES = intArrayOf(
            Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE, Sensor.TYPE_MAGNETIC_FIELD,
            Sensor.TYPE_GRAVITY, Sensor.TYPE_LINEAR_ACCELERATION
        )

        /** Number of recordings already saved with this prefix. */
        fun count(context: Context, prefix: String): Int {
            var n = 0
            while (File(context.filesDir, "${prefix}_${n + 1}.csv").exists()) {
                n++
            }
            return n
        }
    }
}
