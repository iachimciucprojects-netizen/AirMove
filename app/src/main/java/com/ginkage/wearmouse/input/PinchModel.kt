package com.ginkage.wearmouse.input

import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pinch classifier trained by tools/train_pinch3.py (gradient-boosted trees).
 *
 * Input: a window of [W] samples at 50 Hz with 12 channels per sample: accel xyz, gyro xyz, and
 * their sample-to-sample differences. Output: probability that a pinch is centred in the window.
 * The features must match `feats()` in the training script exactly.
 *
 * The model file is the compact binary written by tools/pinch_bin.py.
 */
class PinchModel(input: InputStream) {

    private val baseline: Double
    private val feature: Array<IntArray>
    private val threshold: Array<DoubleArray>
    private val left: Array<IntArray>
    private val right: Array<IntArray>
    private val value: Array<DoubleArray>

    init {
        val buf = ByteBuffer.wrap(input.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        val magic = ByteArray(4).also { buf.get(it) }
        if (!magic.contentEquals(MAGIC) || buf.get().toInt() != VERSION) {
            throw IOException("not a pinch model")
        }
        baseline = buf.double
        val trees = buf.short.toInt() and 0xFFFF
        feature = Array(trees) { IntArray(0) }
        threshold = Array(trees) { DoubleArray(0) }
        left = Array(trees) { IntArray(0) }
        right = Array(trees) { IntArray(0) }
        value = Array(trees) { DoubleArray(0) }
        for (t in 0 until trees) {
            val n = buf.short.toInt() and 0xFFFF
            val f = IntArray(n)
            val th = DoubleArray(n)
            val l = IntArray(n)
            val r = IntArray(n)
            val v = DoubleArray(n)
            for (i in 0 until n) {
                f[i] = buf.get().toInt() and 0xFF
                if (f[i] == LEAF) {
                    v[i] = buf.float.toDouble()
                } else {
                    th[i] = buf.double
                    l[i] = buf.short.toInt() and 0xFFFF
                    r[i] = buf.short.toInt() and 0xFFFF
                }
            }
            feature[t] = f
            threshold[t] = th
            left[t] = l
            right[t] = r
            value[t] = v
        }
    }

    /** @param seg [W] rows x [CH] channels (it is modified). */
    fun probability(seg: Array<DoubleArray>): Double = 1.0 / (1.0 + exp(-rawScore(features(seg))))

    internal fun rawScore(f: DoubleArray): Double {
        var raw = baseline
        for (t in feature.indices) {
            val ft = feature[t]
            var i = 0
            while (ft[i] != LEAF) {
                i = if (f[ft[i]] <= threshold[t][i]) left[t][i] else right[t][i]
            }
            raw += value[t][i]
        }
        return raw
    }

    companion object {
        const val W = 32
        const val CH = 12
        private const val LEAF = 255
        private const val VERSION = 1
        private val MAGIC = byteArrayOf('P'.code.toByte(), 'N'.code.toByte(), 'C'.code.toByte(), 'H'.code.toByte())

        /** 60 features, same order as the Python `feats()`. */
        internal fun features(seg: Array<DoubleArray>): DoubleArray {
            val mid0 = W / 2 - 5
            val mid1 = W / 2 + 5
            // Remove the mean of the accelerometer (gravity / wrist angle).
            for (c in 0 until 3) {
                var m = 0.0
                for (i in 0 until W) m += seg[i][c]
                m /= W
                for (i in 0 until W) seg[i][c] -= m
            }
            val f = DoubleArray(CH * 4 + 12)
            for (c in 0 until CH) {
                var mx = Double.NEGATIVE_INFINITY
                var mn = Double.POSITIVE_INFINITY
                for (i in 0 until W) {
                    mx = max(mx, seg[i][c])
                    mn = min(mn, seg[i][c])
                }
                val sd = std(seg, c, 0, W)
                f[c] = mx
                f[CH + c] = mn
                f[2 * CH + c] = sd
                f[3 * CH + c] = std(seg, c, mid0, mid1) / (sd + 1e-6)
            }
            val m = DoubleArray(W)
            val sorted = DoubleArray(W)
            for (g in 0 until 4) {
                val a = g * 3
                var mx = Double.NEGATIVE_INFINITY
                var arg = 0
                var midMax = Double.NEGATIVE_INFINITY
                for (i in 0 until W) {
                    val s = seg[i]
                    m[i] = sqrt(s[a] * s[a] + s[a + 1] * s[a + 1] + s[a + 2] * s[a + 2])
                    if (m[i] > mx) {
                        mx = m[i]
                        arg = i
                    }
                    if (i in mid0 until mid1) midMax = max(midMax, m[i])
                }
                m.copyInto(sorted)
                sorted.sort()
                val median = (sorted[W / 2 - 1] + sorted[W / 2]) / 2
                f[4 * CH + g] = mx
                f[4 * CH + 4 + g] = arg.toDouble() / W
                f[4 * CH + 8 + g] = midMax / (median + 1e-6)
            }
            return f
        }

        private fun std(seg: Array<DoubleArray>, c: Int, from: Int, to: Int): Double {
            var m = 0.0
            for (i in from until to) m += seg[i][c]
            m /= (to - from)
            var v = 0.0
            for (i in from until to) v += (seg[i][c] - m) * (seg[i][c] - m)
            return sqrt(v / (to - from))
        }
    }
}
