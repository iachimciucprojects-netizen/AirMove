package com.ginkage.wearmouse.ui.round

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.ginkage.wearmouse.input.MouseAction
import com.ginkage.wearmouse.input.MouseSensorListener.HandMode
import com.ginkage.wearmouse.input.SettingsUtil
import com.ginkage.wearmouse.input.SettingsUtil.SettingKey
import com.ginkage.wearmouse.ui.devices.WelcomeActivity
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.BG
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.DIM
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.AMBER
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.SAGE
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.SURFACE

/** Settings in pill-shaped rows, with sub-pages for gestures and action choices. */
class RoundSettingsActivity : Activity() {

    private lateinit var settings: SettingsUtil
    private lateinit var col: LinearLayout
    private lateinit var scroll: ScrollView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        settings = SettingsUtil(this)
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
        when (intent.getIntExtra(EXTRA_PAGE, PAGE_MAIN)) {
            PAGE_GESTURES -> gestures()
            PAGE_CHOOSE -> choose(
                intent.getStringExtra(EXTRA_KEY).orEmpty(),
                intent.getStringExtra(EXTRA_TITLE).orEmpty()
            )
            else -> main()
        }
    }

    // ---------------- pages ----------------

    private fun main() {
        title("Настройки")
        caption("Рука")
        val hand = settings.getMouseHand()
        val hands = LinearLayout(this)
        hands.gravity = Gravity.CENTER
        hands.addView(radioChip("Левая", hand != HandMode.RIGHT) { setHand(HandMode.LEFT) })
        hands.addView(radioChip("Правая", hand == HandMode.RIGHT) { setHand(HandMode.RIGHT) })
        col.addView(hands)

        caption("Компьютер (для кнопок)")
        val os = settings.getInt(DeckActivity.DECK_OS)
        val oses = LinearLayout(this)
        oses.gravity = Gravity.CENTER
        oses.addView(radioChip("Mac", os == DeckActivity.OS_MAC) { setOs(DeckActivity.OS_MAC) })
        oses.addView(radioChip("Windows", os == DeckActivity.OS_WINDOWS) {
            setOs(DeckActivity.OS_WINDOWS)
        })
        col.addView(oses)

        row("✋  Жесты", null) { open(PAGE_GESTURES, null, null) }
        toggle("Курсор мыши", SettingKey.CURSOR_ON)
        caption(withDefault("Чувствительность", settings.getInt(SettingsUtil.SENSITIVITY) == 0))
        levelBar(SettingsUtil.SENSITIVITY, -2, 2)
        caption(withDefault("Сглаживание", settings.getInt(SettingsUtil.SMOOTHING) == 0))
        levelBar(SettingsUtil.SMOOTHING, 0, 4)
        toggle("Жесты ладонью", SettingKey.PALM_SLIDES)
        toggle("Щипок (тест)", SettingKey.FLICK_CLICK)
        row("🤏  Запись данных", null) {
            startActivity(Intent(this, DataCollectActivity::class.java))
        }
        row("💻  Устройства", null) { startActivity(Intent(this, WelcomeActivity::class.java)) }
        row("▶  Обучение", null) { startActivity(Intent(this, IntroActivity::class.java)) }
        row("✕  Выход", null) { finishAffinity() }
        val name = text("Имя часов:\n" + deviceName(), 14f, Color.WHITE, false)
        name.setPadding(0, dp(12), 0, 0)
        col.addView(name)
    }

    private fun deviceName(): String =
        Settings.Global.getString(contentResolver, Settings.Global.DEVICE_NAME) ?: Build.MODEL

    private fun gestures() {
        title("Жесты")
        caption("Экран часов")
        action("Касание", SettingsUtil.TAP_ACTION)
        action("Двойное касание", SettingsUtil.DOUBLE_TAP_ACTION)
        caption("Удержание мышки: выкл / вкл")
        caption("Ладонь вверх")
        action("Повернуть и вернуть", SettingsUtil.PALM_FLIP_ACTION)
        action("Подержать ~1 с", SettingsUtil.PALM_HOLD_ACTION)
        caption("Щипок пальцев (тест)")
        action("Щипок", SettingsUtil.PINCH_ACTION)
        action("Щипок ладонью вверх", SettingsUtil.PALM_PINCH_ACTION)
    }

    private fun choose(key: String, name: String) {
        title(name)
        val cur = settings.getInt(key)
        for (a in MouseAction.ALL) {
            row(MouseAction.label(a), a == cur) {
                settings.putInt(key, a)
                finish()
            }
        }
    }

    // ---------------- widgets ----------------

    private fun open(page: Int, key: String?, name: String?) {
        startActivity(
            Intent(this, RoundSettingsActivity::class.java)
                .putExtra(EXTRA_PAGE, page)
                .putExtra(EXTRA_KEY, key)
                .putExtra(EXTRA_TITLE, name)
        )
    }

    private fun setOs(os: Int) {
        settings.putInt(DeckActivity.DECK_OS, os)
        render()
    }

    private fun setHand(hand: Int) {
        settings.putMouseHand(hand)
        render()
    }

    private fun title(t: String) {
        val v = text(t, 20f, RoundMouseActivity.TITLE, true)
        v.setPadding(0, 0, 0, dp(6))
        col.addView(v)
    }

    private fun caption(t: String) {
        val v = text(t, 14f, SAGE, false)
        v.setPadding(0, dp(10), 0, dp(4))
        col.addView(v)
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

    private fun pill(color: Int): GradientDrawable = pillRadius(color, dp(30))

    /** A full-width pill row; [checked] null = plain, else shows a radio dot. */
    private fun row(label: String, checked: Boolean?, onClick: () -> Unit) {
        val r = LinearLayout(this)
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(dp(16), dp(12), dp(14), dp(12))
        r.background = pill(SURFACE)
        val t = text(label, 15f, Color.WHITE, true)
        t.gravity = Gravity.START
        r.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        if (checked != null) {
            r.addView(dot(checked))
        }
        r.setOnClickListener { onClick() }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(6)
        col.addView(r, lp)
    }

    private fun dot(on: Boolean): View {
        val d = View(this)
        val g = GradientDrawable()
        g.shape = GradientDrawable.OVAL
        g.setStroke(dp(2), if (on) AMBER else Color.WHITE)
        g.setColor(if (on) AMBER else Color.TRANSPARENT)
        d.background = g
        d.layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
        return d
    }

    private fun radioChip(label: String, on: Boolean, onClick: () -> Unit): View {
        val r = LinearLayout(this)
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(dp(8), dp(6), dp(8), dp(6))
        r.addView(dot(on))
        val t = text(label, 15f, Color.WHITE, false)
        t.setPadding(dp(6), 0, 0, 0)
        r.addView(t)
        r.setOnClickListener { onClick() }
        return r
    }

    private fun action(label: String, key: String) {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.VERTICAL
        r.setPadding(dp(16), dp(10), dp(14), dp(10))
        r.background = pill(SURFACE)
        val t = text(label, 15f, Color.WHITE, true)
        t.gravity = Gravity.START
        val v = text(MouseAction.label(settings.getInt(key)), 13f, SAGE, false)
        v.gravity = Gravity.START
        r.addView(t)
        r.addView(v)
        r.setOnClickListener { open(PAGE_CHOOSE, key, label) }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(6)
        col.addView(r, lp)
    }

    private fun toggle(label: String, key: String) {
        val on = settings.getBoolean(key)
        val r = LinearLayout(this)
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(dp(16), dp(12), dp(14), dp(12))
        r.background = pill(SURFACE)
        val t = text(label, 15f, Color.WHITE, true)
        t.gravity = Gravity.START
        r.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        val sw = View(this)
        sw.background = pill(if (on) AMBER else DIM)
        r.addView(sw, LinearLayout.LayoutParams(dp(34), dp(18)))
        r.setOnClickListener {
            settings.setBoolean(key, !settings.getBoolean(key))
            render()
        }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(6)
        col.addView(r, lp)
    }

    /** [−] ■■■□□ [+] — a segmented level from min to max. */
    private fun levelBar(key: String, min: Int, max: Int) {
        val v = settings.getInt(key).coerceIn(min, max)
        val r = LinearLayout(this)
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(dp(6), dp(6), dp(6), dp(6))
        r.background = pill(SURFACE)
        val minus = text("−", 22f, if (v > min) Color.WHITE else DIM, true)
        val plus = text("+", 22f, if (v < max) Color.WHITE else DIM, true)
        val segs = LinearLayout(this)
        segs.gravity = Gravity.CENTER
        for (i in min + 1..max + (if (min == 0) 0 else 1)) {
            val seg = View(this)
            val on = if (min == 0) i <= v else i - 1 <= v
            seg.background = pillRadius(if (on) AMBER else DIM, dp(3))
            val lp = LinearLayout.LayoutParams(0, dp(6), 1f)
            lp.leftMargin = dp(2)
            lp.rightMargin = dp(2)
            segs.addView(seg, lp)
        }
        minus.setOnClickListener {
            settings.putInt(key, maxOf(min, v - 1))
            render()
        }
        plus.setOnClickListener {
            settings.putInt(key, minOf(max, v + 1))
            render()
        }
        r.addView(minus, LinearLayout.LayoutParams(dp(40), dp(40)))
        r.addView(segs, LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(plus, LinearLayout.LayoutParams(dp(40), dp(40)))
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(4)
        col.addView(r, lp)
    }

    private fun pillRadius(color: Int, radius: Int): GradientDrawable {
        val d = GradientDrawable()
        d.cornerRadius = radius.toFloat()
        d.setColor(color)
        return d
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val EXTRA_PAGE = "page"
        private const val EXTRA_KEY = "key"
        private const val EXTRA_TITLE = "title"
        private const val PAGE_MAIN = 0
        private const val PAGE_GESTURES = 1
        private const val PAGE_CHOOSE = 2

        private fun withDefault(label: String, isDefault: Boolean): String =
            if (isDefault) "$label  (обычно)" else label
    }
}
