package com.ginkage.wearmouse.ui.round

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.ginkage.wearmouse.input.SettingsUtil
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.BG
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.DIM
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.PURPLE
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.PURPLE_LIGHT

/** Short how-to: connecting, clicking, slides. Shown once on first launch and from settings. */
class IntroActivity : Activity() {

    private var page = 0
    private lateinit var col: LinearLayout
    private lateinit var scroll: ScrollView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        scroll = ScrollView(this)
        scroll.setBackgroundColor(BG)
        col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER
        val w = resources.displayMetrics.widthPixels
        // Keep the page vertically centered so the button stays in the same place.
        col.minimumHeight = resources.displayMetrics.heightPixels
        col.setPadding(w / 9, w / 12, w / 9, w / 10)
        scroll.addView(col)
        setContentView(scroll)
        render()
    }

    private fun render() {
        col.removeAllViews()
        val (heading, bodyText) = PAGES[page]
        col.addView(text(heading, 16f, Color.rgb(237, 233, 254), true))
        val body = text(bodyText, 12f, Color.WHITE, false)
        body.setLineSpacing(dp(1).toFloat(), 1f)
        body.setPadding(0, dp(8), 0, dp(10))
        col.addView(body)

        val dots = LinearLayout(this)
        dots.gravity = Gravity.CENTER
        for (i in PAGES.indices) {
            val d = View(this)
            val g = GradientDrawable()
            g.shape = GradientDrawable.OVAL
            g.setColor(if (i == page) PURPLE_LIGHT else DIM)
            d.background = g
            val lp = LinearLayout.LayoutParams(dp(7), dp(7))
            lp.leftMargin = dp(4)
            lp.rightMargin = dp(4)
            dots.addView(d, lp)
        }
        col.addView(dots)

        val last = page == PAGES.size - 1
        val next = text(if (last) "Готово" else "›", if (last) 16f else 28f, Color.WHITE, true)
        val bg = GradientDrawable()
        bg.cornerRadius = dp(30).toFloat()
        bg.setColor(PURPLE)
        next.background = bg
        next.setOnClickListener {
            if (last) {
                SettingsUtil(this).putInt(SettingsUtil.INTRO_SHOWN, 1)
                finish()
            } else {
                page++
                render()
                scroll.scrollTo(0, 0)
            }
        }
        val lp = LinearLayout.LayoutParams(if (last) dp(110) else dp(46), dp(46))
        lp.topMargin = dp(8)
        lp.gravity = Gravity.CENTER_HORIZONTAL
        col.addView(next, lp)
    }

    private fun text(t: String, size: Float, color: Int, bold: Boolean): TextView {
        val v = TextView(this)
        v.text = t
        v.textSize = size
        v.setTextColor(color)
        v.gravity = Gravity.CENTER
        if (bold) {
            v.typeface = Typeface.DEFAULT_BOLD
        }
        return v
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        /** Title and body of each page. */
        private val PAGES = listOf(
            "Как подключить" to
                "1. Включите Bluetooth на компьютере\n" +
                "2. Значок компьютера сверху → выберите компьютер\n" +
                "3. Водите рукой: курсор движется",
            "Клик" to
                "Касание мышки: клик\n" +
                "Два касания: двойной клик\n" +
                "Подержать палец: правый клик",
            "Слайды" to
                "Ладонь вверх и обратно: следующий слайд\n" +
                "Подержать ладонь ~1 с: предыдущий\n" +
                "Колёсико часов: прокрутка",
        )
    }
}
