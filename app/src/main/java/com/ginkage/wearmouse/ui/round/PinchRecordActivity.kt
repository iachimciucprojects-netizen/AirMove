package com.ginkage.wearmouse.ui.round

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.BG
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.PURPLE
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.PURPLE_LIGHT

/**
 * Records one scenario from [SCENARIOS]: either guided pinches (the watch buzzes, the wearer
 * pinches) or free movement without pinches. Saved to files/<scenario id>_N.csv via [SensorLog];
 * each buzz is a CUE marker.
 */
class PinchRecordActivity : Activity() {

    /** A recording task in the list. */
    internal class Scenario(
        val id: String,
        val title: String,
        val hint: String,
        /** Number of cues; 0 means free movement for [seconds]. */
        val cues: Int,
        /** Pinches per cue (2 = double pinch). */
        val perCue: Int,
        val gapMs: Long,
        val seconds: Int,
    ) {
        fun isPinch(): Boolean = cues > 0
    }

    private val handler = Handler(Looper.getMainLooper())
    private var log: SensorLog? = null
    private lateinit var sc: Scenario
    private lateinit var big: TextView
    private lateinit var small: TextView
    private var cue = 0
    private var done = false
    private var vibrator: Vibrator? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        sc = SCENARIOS[intent.getIntExtra(EXTRA_SCENARIO, 0)]
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER
        col.setBackgroundColor(BG)
        val pad = resources.displayMetrics.widthPixels / 8
        col.setPadding(pad, pad, pad, pad)
        big = TextView(this)
        big.textSize = 26f
        big.setTextColor(Color.WHITE)
        big.gravity = Gravity.CENTER
        small = TextView(this)
        small.textSize = 14f
        small.setTextColor(PURPLE_LIGHT)
        small.gravity = Gravity.CENTER
        col.addView(big)
        col.addView(small)
        setContentView(col)

        vibrator = getSystemService(Vibrator::class.java)
        val log = SensorLog(this)
        this.log = log
        if (!log.start(this, sc.id)) {
            big.text = "Ошибка записи"
            return
        }
        big.text = "Приготовьтесь"
        small.text = sc.title + "\n" + sc.hint +
            if (sc.isPinch()) "\nПо вибрации: щипок" else "\nНе касайтесь пальцами"
        handler.postDelayed({ if (sc.isPinch()) nextCue() else startFree() }, 4000)
    }

    private fun nextCue() {
        if (cue >= sc.cues) {
            finishRecording()
            return
        }
        cue++
        log?.mark("CUE", cue)
        big.text = if (sc.perCue == 2) "Двойной" else "Щипок"
        big.setTextColor(PURPLE)
        small.text = "$cue из ${sc.cues}"
        vibrator?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
        handler.postDelayed({ big.setTextColor(Color.WHITE) }, 600)
        handler.postDelayed({ nextCue() }, sc.gapMs)
    }

    private fun startFree() {
        log?.mark("FREE", sc.seconds)
        big.text = "Без щипков"
        vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 80, 120, 80), -1))
        tick(sc.seconds)
    }

    private fun tick(left: Int) {
        if (left <= 0) {
            finishRecording()
            return
        }
        small.text = "${sc.hint}\n$left с"
        handler.postDelayed({ tick(left - 1) }, 1000)
    }

    private fun finishRecording() {
        log?.let {
            it.mark("END", 0)
            it.stop()
        }
        done = true
        big.text = "Готово"
        big.setTextColor(Color.WHITE)
        small.text = "Запись сохранена"
        vibrator?.vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
        handler.postDelayed({ finish() }, 1500)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (!done) {
            log?.discard() // left early: don't keep a half recording
        }
        super.onDestroy()
    }

    companion object {
        internal const val EXTRA_SCENARIO = "scenario"

        internal val SCENARIOS = arrayOf(
            Scenario(
                "pinch_table", "Щипки: локоть на столе",
                "Рука как с мышкой, локоть на столе", 25, 1, 2500, 0
            ),
            Scenario(
                "pinch_air", "Щипки: рука в воздухе",
                "Рука вытянута, как указка", 25, 1, 2500, 0
            ),
            Scenario(
                "pinch_stand", "Щипки: стоя",
                "Стоя, рука свободно", 25, 1, 2500, 0
            ),
            Scenario(
                "pinch_slow", "Медленные щипки",
                "Плавно, до чёткого касания", 20, 1, 3000, 0
            ),
            Scenario(
                "pinch_fast", "Быстрые щипки",
                "Коротко и легко", 20, 1, 2000, 0
            ),
            Scenario(
                "pinch_move", "Щипки в движении",
                "Водите рукой и щипайте на ходу", 25, 1, 2500, 0
            ),
            Scenario(
                "pinch_double", "Двойной щипок",
                "Два щипка подряд", 15, 2, 3000, 0
            ),
            Scenario(
                "none_point", "Без щипков: курсор",
                "Водите рукой, как мышкой", 0, 0, 0, 45
            ),
            Scenario(
                "none_type", "Без щипков: клавиатура",
                "Печатайте на клавиатуре", 0, 0, 0, 45
            ),
            Scenario(
                "none_talk", "Без щипков: жесты",
                "Разговаривайте руками", 0, 0, 0, 45
            ),
            Scenario(
                "none_daily", "Без щипков: быт",
                "Возьмите чашку, почешитесь, поправьте волосы", 0, 0, 0, 45
            ),
            Scenario(
                "none_walk", "Без щипков: ходьба",
                "Походите по комнате", 0, 0, 0, 45
            ),
            Scenario(
                "none_fingers", "Без щипков: пальцы",
                "Шевелите пальцами, сжимайте кулак, не касаясь большим", 0, 0, 0, 45
            ),
        )
    }
}
