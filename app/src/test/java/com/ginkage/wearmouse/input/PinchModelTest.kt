package com.ginkage.wearmouse.input

import java.io.File
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

/** The binary model in assets must score exactly like the text model it was converted from. */
class PinchModelTest {

    private class TextNode(val leaf: Boolean, val feature: Int, val threshold: Double,
                           val left: Int, val right: Int, val value: Double)

    @Test
    fun binaryMatchesText() {
        val lines = javaClass.classLoader!!.getResource("pinch_model.txt").readText().lines()
        val head = lines[0].trim().split(" ")
        val baseline = head[0].toDouble()
        var pos = 1
        val trees = List(head[1].toInt()) {
            val n = lines[pos++].trim().toInt()
            List(n) {
                val p = lines[pos++].trim().split(" ")
                TextNode(p[0] == "1", p[1].toInt(), p[2].toDouble(), p[3].toInt(), p[4].toInt(), p[5].toDouble())
            }
        }
        val model = File("src/main/assets/pinch_model.bin").inputStream().use { PinchModel(it) }

        // Feature values right around the real split points exercise both branches of every node.
        val splits = trees.flatten().filter { !it.leaf }.groupBy({ it.feature }, { it.threshold })
        val rnd = Random(1)
        repeat(20000) {
            val f = DoubleArray(60) { i ->
                val s = splits[i]
                if (s == null) rnd.nextDouble() else s[rnd.nextInt(s.size)] + (rnd.nextDouble() - 0.5) * 1e-3
            }
            var expected = baseline
            for (nodes in trees) {
                var i = 0
                while (!nodes[i].leaf) i = if (f[nodes[i].feature] <= nodes[i].threshold) nodes[i].left else nodes[i].right
                expected += nodes[i].value
            }
            assertEquals(expected, model.rawScore(f), 1e-5)
        }
    }

    @Test
    fun probabilityOfQuietWindowIsLow() {
        val model = File("src/main/assets/pinch_model.bin").inputStream().use { PinchModel(it) }
        val seg = Array(PinchModel.W) { DoubleArray(PinchModel.CH) }
        val p = model.probability(seg)
        assert(abs(p) < 0.5) { "p=$p" }
    }
}
