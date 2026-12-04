/*
 * Copyright 2018 Google LLC All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.ginkage.wearmouse.sensors

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlin.math.sqrt

/**
 * Helper class to gather some stats and store the calibration data. Right now it calculates a lot
 * more stats than actually needed. Some of them are used for logging the sensors quality (and
 * filing bugs), other may be required in the future, e.g. for bias.
 *
 * @param context The Context to access shared preferences with.
 */
internal class CalibrationData(context: Context) {

    private val sharedPref: SharedPreferences =
        context.getSharedPreferences(DATA_PREF, Context.MODE_PRIVATE)

    private var count = 0
    private var complete = false
    private val sum = Vector()
    private val sumSq = Vector()
    private val mean = Vector()
    private val m2 = Vector()
    private val d = Vector()
    private val s2 = Vector()
    private val sigma = Vector()
    private val s = Vector()
    private val delta = Vector()
    private val low = Vector()
    private val high = Vector()
    private val temp = Vector()
    private val median = Vector()
    private var xData = ArrayList<Float>()
    private var yData = ArrayList<Float>()
    private var zData = ArrayList<Float>()

    init {
        readData()
    }

    /**
     * Check if the sensors were calibrated before.
     *
     * @return `true` if calibration data is available, or `false` otherwise.
     */
    fun isComplete(): Boolean = complete

    /** Prepare to collect new calibration data. */
    fun reset() {
        complete = false
        count = 0
        sum.reset()
        sumSq.reset()
        mean.reset()
        median.reset()
        sigma.reset()
        delta.reset()
        xData = ArrayList()
        yData = ArrayList()
        zData = ArrayList()
        storeData()
    }

    /** Three-axis median vector of the gyroscope readings. */
    fun getMedian(): Vector = median

    /** Three-axis mean vector of the gyroscope readings. */
    fun getMean(): Vector = mean

    /** Three-axis standard deviation vector of the gyroscope readings. */
    fun getSigma(): Vector = sigma

    /** Three-axis confidence interval size vector of the gyroscope readings. */
    fun getDelta(): Vector = delta

    /**
     * Add a new gyroscope reading to the stats.
     *
     * @param data gyroscope values vector.
     * @return `true` if we now have enough data for calibration, or `false` otherwise.
     */
    fun add(data: FloatArray): Boolean {
        if (complete) {
            return true
        }

        xData.add(data[0])
        yData.add(data[1])
        zData.add(data[2])

        sum.add(temp.set(data[0].toDouble(), data[1].toDouble(), data[2].toDouble()))
        sumSq.add(temp.square())
        count++

        if (count >= Nn[Nn.size - 1]) {
            calcDelta()
        }

        return complete
    }

    // Calculates the confidence interval (mean +- delta) and some other related values, like
    // standard deviation, etc. See https://en.wikipedia.org/wiki/Student%27s_t-distribution
    fun calcDelta() {
        val idx = Nn.binarySearch(count)
        median.set(
            medianOf(xData).toDouble(), medianOf(yData).toDouble(), medianOf(zData).toDouble())

        val n = count.toDouble()
        mean.set(sum).divide(n)
        m2.set(mean).square()
        d.set(sumSq).divide(n).subtract(m2)
        s2.set(d).multiply(n).divide(n - 1)
        sigma.set(d).sqrt()
        s.set(s2).sqrt()
        delta.set(s).multiply(Tn[idx]).divide(sqrt(n))
        low.set(mean).subtract(delta)
        high.set(mean).add(delta)

        Log.d(
            TAG,
            String.format(
                "M[x] = { %f ... %f }  //  median = %f" +
                    "  //  avg = %f  //  delta = %f  //  sigma = %f\n" +
                    "M[y] = { %f ... %f }  //  median = %f" +
                    "  //  avg = %f  //  delta = %f  //  sigma = %f\n" +
                    "M[z] = { %f ... %f }  //  median = %f" +
                    "  //  avg = %f  //  delta = %f  //  sigma = %f",
                low.x, high.x, median.x, mean.x, delta.x, sigma.x,
                low.y, high.y, median.y, mean.y, delta.y, sigma.y,
                low.z, high.z, median.z, mean.z, delta.z, sigma.z,
            ),
        )

        if (idx == Nn.size - 1) {
            complete = true
            storeData()
        }
    }

    fun readData() {
        mean.set(requireNotNull(sharedPref.getString(KEY_MEAN, "0,0,0")))
        median.set(requireNotNull(sharedPref.getString(KEY_MEDIAN, "0,0,0")))
        sigma.set(requireNotNull(sharedPref.getString(KEY_SIGMA, "0,0,0")))
        delta.set(requireNotNull(sharedPref.getString(KEY_DELTA, "0,0,0")))
        complete = sharedPref.getBoolean(KEY_COMPLETE, false)
    }

    private fun storeData() {
        sharedPref
            .edit()
            .putString(KEY_MEAN, mean.toString())
            .putString(KEY_MEDIAN, median.toString())
            .putString(KEY_SIGMA, sigma.toString())
            .putString(KEY_DELTA, delta.toString())
            .putBoolean(KEY_COMPLETE, complete)
            .apply()
    }

    companion object {
        private const val TAG = "CalibrationData"

        private const val DATA_PREF = "com.ginkage.wearmouse.CALIBRATION"
        const val KEY_MEDIAN = "median"
        const val KEY_MEAN = "mean"
        const val KEY_SIGMA = "sigma"
        const val KEY_DELTA = "delta"
        const val KEY_COMPLETE = "complete"

        // Student's distribution T values for 95% (two-sided) confidence interval.
        private val Tn = doubleArrayOf(
            12.71, 4.303, 3.182, 2.776, 2.571, 2.447, 2.365, 2.306, 2.262, 2.228,
            2.201, 2.179, 2.160, 2.145, 2.131, 2.120, 2.110, 2.101, 2.093, 2.086,
            2.080, 2.074, 2.069, 2.064, 2.060, 2.056, 2.052, 2.048, 2.045, 2.042,
            2.021, 2.009, 2.000, 1.990, 1.984, 1.980, 1.960,
        )

        // Number of samples (degrees of freedom) for the corresponding T values.
        private val Nn = intArrayOf(
            1, 2, 3, 4, 5, 6, 7, 8, 9, 10,
            11, 12, 13, 14, 15, 16, 17, 18, 19, 20,
            21, 22, 23, 24, 25, 26, 27, 28, 29, 30,
            40, 50, 60, 80, 100, 120, 200,
        )

        private fun medianOf(list: MutableList<Float>): Float {
            list.sort()
            val count = list.size
            val middle = count / 2
            return if (count % 2 == 1) {
                list[middle]
            } else {
                (list[middle - 1] + list[middle]) / 2.0f
            }
        }
    }
}
