package com.ginkage.wearmouse.ui.round

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.BG
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.PURPLE_LIGHT
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.SURFACE

/** The recording checklist: pinch test (logs our errors) plus every scenario with its count. */
class DataCollectActivity : Activity() {

    private lateinit var col: LinearLayout
    private lateinit var scroll: ScrollView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val w = resources.displayMetrics.widthPixels
        col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_HORIZONTAL
        col.setPadding(w / 10, w / 7, w / 10, w / 4)
        scroll = ScrollView(this)
        scroll.setBackgroundColor(BG)
        scroll.addView(col)
        scroll.isFocusable = true
        scroll.isFocusableInTouchMode = true
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        render()
        scroll.requestFocus()
    }

    private fun render() {
        col.removeAllViews()
        col.addView(text("Запись данных", 18f, Color.rgb(237, 233, 254), true))
        caption("Наши ошибки")
        row(
            "🧪  Тест щипка",
            "записей: " + SensorLog.count(this, PinchTestActivity.PREFIX)
        ) { startActivity(Intent(this, PinchTestActivity::class.java)) }
        caption("Щипки по сигналу")
        val scenarios = PinchRecordActivity.SCENARIOS
        for (i in scenarios.indices) {
            val s = scenarios[i]
            if (i > 0 && !s.isPinch() && scenarios[i - 1].isPinch()) {
                caption("Без щипков")
            }
            val n = SensorLog.count(this, s.id)
            row(s.title, if (n == 0) "не записано" else "✓ записей: $n") {
                startActivity(
                    Intent(this, PinchRecordActivity::class.java)
                        .putExtra(PinchRecordActivity.EXTRA_SCENARIO, i)
                )
            }
        }
    }

    private fun caption(s: String) {
        val v = text(s, 13f, PURPLE_LIGHT, false)
        v.setPadding(0, dp(10), 0, dp(2))
        col.addView(v)
    }

    private fun row(title: String, sub: String, onClick: () -> Unit) {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.VERTICAL
        r.setPadding(dp(16), dp(9), dp(14), dp(9))
        val d = GradientDrawable()
        d.cornerRadius = dp(26).toFloat()
        d.setColor(SURFACE)
        r.background = d
        val a = text(title, 14f, Color.WHITE, true)
        a.gravity = Gravity.START
        val c = text(sub, 12f, PURPLE_LIGHT, false)
        c.gravity = Gravity.START
        r.addView(a)
        r.addView(c)
        r.setOnClickListener { onClick() }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(5)
        col.addView(r, lp)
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
}
