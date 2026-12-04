package com.ginkage.wearmouse.ui.round

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.ginkage.wearmouse.input.FlickClickDetector
import com.ginkage.wearmouse.input.PinchDetector
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.BG
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.DIM
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.PURPLE
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.PURPLE_LIGHT
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.SURFACE

/**
 * Pinch test that logs our mistakes. The current detector runs; on each detection the watch buzzes
 * and asks "was it a pinch?" (✓ / ✗). If the wearer pinched and nothing happened, they tap
 * "Пропуск". Everything is recorded with the raw sensors (DETECT, OK, FALSE, MISS markers) so the
 * errors can be used for training.
 */
class PinchTestActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private var log: SensorLog? = null
    private var detector: PinchDetector? = null
    private var vibrator: Vibrator? = null
    private lateinit var status: TextView
    private lateinit var counts: TextView
    private lateinit var ask: LinearLayout
    private var detected = 0
    private var ok = 0
    private var falses = 0
    private var missed = 0
    private var asking = false

    private val askTimeout = Runnable { showAsk(false) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        vibrator = getSystemService(Vibrator::class.java)

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER
        col.setBackgroundColor(BG)
        val w = resources.displayMetrics.widthPixels
        col.setPadding(w / 9, w / 12, w / 9, w / 12)

        status = text("Щипайте как обычно", 15f, Color.WHITE, true)
        col.addView(status)
        counts = text("", 12f, PURPLE_LIGHT, false)
        counts.setPadding(0, dp(4), 0, dp(8))
        col.addView(counts)

        ask = LinearLayout(this)
        ask.gravity = Gravity.CENTER
        ask.addView(button("✓ Да", PURPLE) { answer(true) }, btnLp(dp(70)))
        ask.addView(button("✗ Нет", SURFACE) { answer(false) }, btnLp(dp(70)))
        ask.visibility = View.INVISIBLE
        col.addView(ask)

        val miss = button("Пропуск", SURFACE) { onMiss() }
        val lp = btnLp(dp(150))
        lp.topMargin = dp(8)
        col.addView(miss, lp)
        val end = button("Завершить", DIM) { finish() }
        val lp2 = btnLp(dp(120))
        lp2.topMargin = dp(6)
        col.addView(end, lp2)
        setContentView(col)

        val log = SensorLog(this)
        this.log = log
        if (!log.start(this, PREFIX)) {
            status.text = "Ошибка записи"
            return
        }
        val detector = PinchDetector(
            this,
            object : FlickClickDetector.Listener {
                override fun onFlick(spikeStartMs: Long) {
                    handler.post { onDetect() }
                }
            }
        )
        this.detector = detector
        detector.start()
        updateCounts()
    }

    private fun onDetect() {
        if (asking) {
            return // still waiting for an answer to the previous one
        }
        detected++
        log?.mark("DETECT", detected)
        vibrator?.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
        status.text = "Это был щипок?"
        showAsk(true)
    }

    private fun showAsk(show: Boolean) {
        asking = show
        ask.visibility = if (show) View.VISIBLE else View.INVISIBLE
        handler.removeCallbacks(askTimeout)
        if (show) {
            handler.postDelayed(askTimeout, ASK_MS)
        } else {
            status.text = "Щипайте как обычно"
        }
    }

    private fun answer(wasPinch: Boolean) {
        if (wasPinch) {
            ok++
            log?.mark("OK", detected)
        } else {
            falses++
            log?.mark("FALSE", detected)
        }
        showAsk(false)
        updateCounts()
    }

    private fun onMiss() {
        missed++
        log?.mark("MISS", missed)
        vibrator?.vibrate(VibrationEffect.createOneShot(20, VibrationEffect.DEFAULT_AMPLITUDE))
        updateCounts()
    }

    private fun updateCounts() {
        counts.text = "Верно $ok · Ложно $falses · Пропуск $missed"
    }

    private fun btnLp(width: Int): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(width, dp(44))
        lp.leftMargin = dp(4)
        lp.rightMargin = dp(4)
        lp.gravity = Gravity.CENTER_HORIZONTAL
        return lp
    }

    private fun button(label: String, color: Int, onClick: () -> Unit): TextView {
        val v = text(label, 14f, Color.WHITE, true)
        val d = GradientDrawable()
        d.cornerRadius = dp(22).toFloat()
        d.setColor(color)
        v.background = d
        v.setOnClickListener { onClick() }
        return v
    }

    private fun text(s: String, size: Float, color: Int, bold: Boolean): TextView {
        val v = TextView(this)
        v.text = s
        v.textSize = size
        v.setTextColor(color)
        v.gravity = Gravity.CENTER
        if (bold) {
            v.typeface = Typeface.DEFAULT_BOLD
        }
        return v
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        detector?.stop()
        log?.let {
            it.mark("END", 0)
            it.stop()
        }
        super.onDestroy()
    }

    companion object {
        internal const val PREFIX = "pinchtest"
        private const val ASK_MS = 3000L
    }
}
