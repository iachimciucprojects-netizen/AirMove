package com.ginkage.wearmouse.ui.round

import android.app.Activity
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.input.KeySender
import com.ginkage.wearmouse.input.Keys
import com.ginkage.wearmouse.input.SettingsUtil
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.AMBER
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.BG
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.DIM
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.SAGE
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.SURFACE
import com.ginkage.wearmouse.ui.round.RoundMouseActivity.Companion.TITLE
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Button deck: media keys, slide control and window shortcuts sent to the computer as a Bluetooth
 * keyboard, so nothing has to be installed on the computer. Swipe sideways between pages; the
 * crown changes the volume, the slide or the app depending on the page.
 */
class DeckActivity : Activity() {

    private val hid = HidDataSender.getInstance()
    private lateinit var keys: KeySender
    private lateinit var settings: SettingsUtil
    private lateinit var deck: DeckView
    private var crown = 0f

    private val listener =
        object : HidDataSender.ProfileListener {
            override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
                deck.connected = hid.isConnected()
            }

            override fun onAppStatusChanged(registered: Boolean) {
                deck.connected = hid.isConnected()
            }

            override fun onServiceStateChanged(proxy: BluetoothProfile?) {}
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        settings = SettingsUtil(this)
        keys = KeySender(hid)
        deck = DeckView(this)
        deck.page = settings.getInt(DECK_PAGE).coerceIn(0, PAGES - 1)
        deck.onPress = { press(it) }
        deck.onPage = { settings.putInt(DECK_PAGE, it) }
        setContentView(deck)
        hid.register(this, listener)
    }

    override fun onResume() {
        super.onResume()
        deck.mac = settings.getInt(DECK_OS) == OS_MAC
        deck.connected = hid.isConnected()
        deck.requestFocus()
    }

    override fun onPause() {
        keys.releaseAll()
        super.onPause()
    }

    override fun onDestroy() {
        hid.unregister(this, listener)
        keys.close()
        super.onDestroy()
    }

    override fun onGenericMotionEvent(ev: MotionEvent): Boolean {
        if (ev.action != MotionEvent.ACTION_SCROLL) return super.onGenericMotionEvent(ev)
        crown += -ev.getAxisValue(MotionEvent.AXIS_SCROLL)
        while (abs(crown) >= CROWN_STEP) {
            val up = crown < 0
            crown -= if (up) -CROWN_STEP else CROWN_STEP
            when (deck.page) {
                PAGE_MUSIC -> send(if (up) Action.VOLUME_DOWN else Action.VOLUME_UP)
                PAGE_SLIDES -> send(if (up) Action.LEFT else Action.RIGHT)
                else -> if (up) keys.switchApp(switchModifier(), back = true) else send(Action.APPS)
            }
        }
        return true
    }

    private fun press(a: Action) {
        deck.performHapticFeedback(
            HapticFeedbackConstants.VIRTUAL_KEY, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING)
        send(a)
    }

    private fun switchModifier() = if (deck.mac) Keys.GUI else Keys.ALT

    private fun send(a: Action) {
        val mac = deck.mac
        val cmd = if (mac) Keys.GUI else Keys.CTRL
        when (a) {
            Action.PLAY -> keys.media(Keys.PLAY_PAUSE)
            Action.PREV -> keys.media(Keys.PREV_TRACK)
            Action.NEXT -> keys.media(Keys.NEXT_TRACK)
            Action.VOLUME_UP -> keys.media(Keys.VOLUME_UP)
            Action.VOLUME_DOWN -> keys.media(Keys.VOLUME_DOWN)
            Action.MUTE -> keys.media(Keys.MUTE)
            Action.LEFT -> keys.combo(0, Keys.LEFT)
            Action.RIGHT -> keys.combo(0, Keys.RIGHT)
            Action.UP -> keys.combo(0, Keys.UP)
            Action.DOWN -> keys.combo(0, Keys.DOWN)
            Action.SPACE -> keys.combo(0, Keys.SPACE)
            Action.ESC -> keys.combo(0, Keys.ESC)
            Action.SHOW -> if (mac) keys.combo(Keys.GUI, Keys.ENTER)
                           else keys.combo(0, Keys.F5)
            Action.APPS -> keys.switchApp(switchModifier(), back = false)
            Action.OVERVIEW -> if (mac) keys.combo(Keys.CTRL, Keys.UP)
                               else keys.combo(Keys.GUI, Keys.TAB)
            Action.DESKTOP -> if (mac) keys.combo(Keys.GUI, Keys.F3)
                              else keys.combo(Keys.GUI, Keys.D)
            Action.SPACE_LEFT -> if (mac) keys.combo(Keys.CTRL, Keys.LEFT)
                                 else keys.combo(Keys.CTRL or Keys.GUI, Keys.LEFT)
            Action.SPACE_RIGHT -> if (mac) keys.combo(Keys.CTRL, Keys.RIGHT)
                                  else keys.combo(Keys.CTRL or Keys.GUI, Keys.RIGHT)
            Action.SCREENSHOT -> if (mac) keys.combo(Keys.GUI or Keys.SHIFT, Keys.N4)
                                 else keys.combo(Keys.GUI or Keys.SHIFT, Keys.S)
            Action.LOCK -> if (mac) keys.combo(Keys.CTRL or Keys.GUI, Keys.Q)
                           else keys.combo(Keys.GUI, Keys.L)
            Action.CLOSE_TAB -> keys.combo(cmd, Keys.W)
            Action.SEARCH -> if (mac) keys.combo(Keys.GUI, Keys.SPACE)
                             else keys.combo(Keys.GUI, 0)
        }
    }

    /** What a deck button does; the key combination depends on Mac or Windows. */
    enum class Action {
        PLAY, PREV, NEXT, VOLUME_UP, VOLUME_DOWN, MUTE,
        LEFT, RIGHT, UP, DOWN, SPACE, ESC, SHOW,
        APPS, OVERVIEW, DESKTOP, SPACE_LEFT, SPACE_RIGHT, SCREENSHOT, LOCK, CLOSE_TAB, SEARCH,
    }

    enum class Glyph { PLAY_PAUSE, PREV, NEXT, VOL_UP, VOL_DOWN, MUTE, TEXT }

    /** One round button: centre in -1..1 screen units, radius in the same units. */
    class Button(
        val x: Float, val y: Float, val r: Float,
        val glyph: Glyph, val text: String, val name: String, val action: Action,
        val textWin: String = text,
    )

    /** Draws the pages of round buttons and handles taps and page swipes. */
    class DeckView(c: Context) : View(c) {
        var onPress: (Action) -> Unit = {}
        var onPage: (Int) -> Unit = {}
        var page = 0
            set(v) { field = v; invalidate() }
        var mac = true
            set(v) { field = v; invalidate() }
        var connected = false
            set(v) { field = v; invalidate() }

        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val glyph = Paint(Paint.ANTI_ALIAS_FLAG)
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        private val path = Path()
        private var pressed: Button? = null
        private var flash: Button? = null
        private var caption: String? = null
        private var downX = 0f
        private var downY = 0f
        private var swiping = false

        private val clearFlash = Runnable { flash = null; invalidate() }
        private val clearCaption = Runnable { caption = null; invalidate() }

        init {
            setBackgroundColor(BG)
            isFocusable = true
            isFocusableInTouchMode = true
        }

        // Let Wear OS swipe-to-dismiss only on the first page; elsewhere a right swipe pages back.
        override fun canScrollHorizontally(direction: Int): Boolean =
            if (direction < 0) page > 0 else page < PAGES - 1

        override fun onDraw(canvas: Canvas) {
            val s = minOf(width, height).toFloat()
            val h = s / 2f
            val cx = width / 2f
            val cy = height / 2f

            // Title (or the full name of the button just pressed) and page dots.
            text.color = if (caption != null) AMBER else SAGE
            text.textSize = s * 0.058f
            val title = when {
                !connected -> "Не подключено"
                caption != null -> caption!!
                else -> TITLES[page]
            }
            canvas.drawText(title, cx, cy - h * 0.80f, text)
            for (i in 0 until PAGES) {
                fill.color = if (i == page) AMBER else DIM
                canvas.drawCircle(cx + (i - (PAGES - 1) / 2f) * s * 0.045f, cy + h * 0.86f,
                    s * 0.011f, fill)
            }

            for (b in PAGE_BUTTONS[page]) {
                val bx = cx + b.x * h
                val by = cy + b.y * h
                val br = b.r * h
                val active = b === pressed || b === flash
                fill.color = when {
                    active -> AMBER
                    !connected -> Color.rgb(20, 22, 16)
                    else -> SURFACE
                }
                canvas.drawCircle(bx, by, br, fill)
                val ink = when {
                    active -> Color.BLACK
                    !connected -> DIM
                    b.glyph == Glyph.PLAY_PAUSE -> AMBER
                    else -> TITLE
                }
                drawGlyph(canvas, b, bx, by, br, ink)
            }
        }

        private fun drawGlyph(canvas: Canvas, b: Button, x: Float, y: Float, r: Float, ink: Int) {
            glyph.color = ink
            glyph.style = Paint.Style.FILL
            val u = r * 0.36f
            when (b.glyph) {
                Glyph.PLAY_PAUSE -> {
                    triangle(x - u * 1.15f, y, u * 1.1f, right = true)
                    canvas.drawPath(path, glyph)
                    canvas.drawRect(x + u * 0.25f, y - u, x + u * 0.6f, y + u, glyph)
                    canvas.drawRect(x + u * 0.85f, y - u, x + u * 1.2f, y + u, glyph)
                }
                Glyph.NEXT, Glyph.PREV -> {
                    val right = b.glyph == Glyph.NEXT
                    val d = if (right) 1 else -1
                    triangle(x - d * u * 1.25f, y, u * 0.8f, right)
                    canvas.drawPath(path, glyph)
                    triangle(x - d * u * 0.45f, y, u * 0.8f, right)
                    canvas.drawPath(path, glyph)
                    val bar = x + d * u * 1.05f
                    canvas.drawRect(bar - u * 0.14f, y - u * 0.8f, bar + u * 0.14f,
                        y + u * 0.8f, glyph)
                }
                Glyph.VOL_UP, Glyph.VOL_DOWN, Glyph.MUTE -> {
                    val sx = x - u * 0.55f
                    path.reset()
                    path.moveTo(sx - u * 0.75f, y - u * 0.38f)
                    path.lineTo(sx - u * 0.25f, y - u * 0.38f)
                    path.lineTo(sx + u * 0.35f, y - u * 0.9f)
                    path.lineTo(sx + u * 0.35f, y + u * 0.9f)
                    path.lineTo(sx - u * 0.25f, y + u * 0.38f)
                    path.lineTo(sx - u * 0.75f, y + u * 0.38f)
                    path.close()
                    canvas.drawPath(path, glyph)
                    glyph.style = Paint.Style.STROKE
                    glyph.strokeWidth = u * 0.22f
                    glyph.strokeCap = Paint.Cap.ROUND
                    val mx = x + u * 0.65f
                    val m = u * 0.38f
                    when (b.glyph) {
                        Glyph.VOL_UP -> {
                            canvas.drawLine(mx - m, y, mx + m, y, glyph)
                            canvas.drawLine(mx, y - m, mx, y + m, glyph)
                        }
                        Glyph.VOL_DOWN -> canvas.drawLine(mx - m, y, mx + m, y, glyph)
                        else -> {
                            canvas.drawLine(mx - m, y - m, mx + m, y + m, glyph)
                            canvas.drawLine(mx - m, y + m, mx + m, y - m, glyph)
                        }
                    }
                }
                Glyph.TEXT -> {
                    val label = if (mac) b.text else b.textWin
                    text.color = ink
                    text.textSize = r * when { label.length == 1 -> 0.85f; label.length == 2 -> 0.6f; else -> 0.4f }
                    val fm = text.fontMetrics
                    canvas.drawText(label, x, y - (fm.ascent + fm.descent) / 2f, text)
                }
            }
        }

        private fun triangle(left: Float, y: Float, size: Float, right: Boolean) {
            path.reset()
            if (right) {
                path.moveTo(left, y - size)
                path.lineTo(left + size * 1.6f, y)
                path.lineTo(left, y + size)
            } else {
                path.moveTo(left, y - size)
                path.lineTo(left - size * 1.6f, y)
                path.lineTo(left, y + size)
            }
            path.close()
        }

        private fun hit(x: Float, y: Float): Button? {
            val h = minOf(width, height) / 2f
            val ux = (x - width / 2f) / h
            val uy = (y - height / 2f) / h
            // A little extra margin: fingers are big and the buttons are small.
            return PAGE_BUTTONS[page].firstOrNull { hypot(ux - it.x, uy - it.y) <= it.r * 1.12f }
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.x
                    downY = e.y
                    swiping = false
                    pressed = hit(e.x, e.y)
                    invalidate()
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!swiping && abs(e.x - downX) > width * 0.12f &&
                        abs(e.x - downX) > abs(e.y - downY)) {
                        swiping = true
                        pressed = null
                        invalidate()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val dx = e.x - downX
                    if (swiping) {
                        val next = if (dx < 0) page + 1 else page - 1
                        if (next in 0 until PAGES) {
                            page = next
                            onPage(next)
                            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    } else {
                        val b = pressed
                        if (b != null && hit(e.x, e.y) === b) {
                            onPress(b.action)
                            flash = b
                            caption = b.name
                            removeCallbacks(clearFlash)
                            removeCallbacks(clearCaption)
                            postDelayed(clearFlash, 150)
                            postDelayed(clearCaption, 1400)
                        }
                    }
                    pressed = null
                    invalidate()
                }
                MotionEvent.ACTION_CANCEL -> {
                    pressed = null
                    invalidate()
                }
            }
            return true
        }
    }

    companion object {
        const val DECK_OS = "int_deckOs"
        const val DECK_PAGE = "int_deckPage"
        const val OS_MAC = 0
        const val OS_WINDOWS = 1

        private const val CROWN_STEP = 1f
        private const val PAGE_MUSIC = 0
        private const val PAGE_SLIDES = 1
        private const val PAGES = 3
        private val TITLES = arrayOf("Музыка", "Слайды", "Окна")

        // Layout in screen units: a big centre, four around it, small ones on the diagonals.
        private const val C = 0.27f
        private const val R = 0.18f
        private const val D = 0.555f
        private const val Q = 0.13f
        private const val G = 0.43f

        private val PAGE_BUTTONS = arrayOf(
            listOf(
                Button(0f, 0f, C, Glyph.PLAY_PAUSE, "", "Пауза / играть", Action.PLAY),
                Button(-D, 0f, R, Glyph.PREV, "", "Предыдущий трек", Action.PREV),
                Button(D, 0f, R, Glyph.NEXT, "", "Следующий трек", Action.NEXT),
                Button(0f, -D, R, Glyph.VOL_UP, "", "Громче", Action.VOLUME_UP),
                Button(0f, D, R, Glyph.VOL_DOWN, "", "Тише", Action.VOLUME_DOWN),
                Button(G, G, Q, Glyph.MUTE, "", "Без звука", Action.MUTE),
            ),
            listOf(
                Button(0f, 0f, C, Glyph.TEXT, "→", "Следующий слайд", Action.RIGHT),
                Button(-D, 0f, R, Glyph.TEXT, "←", "Предыдущий слайд", Action.LEFT),
                Button(D, 0f, R, Glyph.TEXT, "␣", "Пробел", Action.SPACE),
                Button(0f, -D, R, Glyph.TEXT, "↑", "Вверх", Action.UP),
                Button(0f, D, R, Glyph.TEXT, "↓", "Вниз", Action.DOWN),
                Button(-G, -G, Q, Glyph.TEXT, "▶", "Начать показ", Action.SHOW, "F5"),
                Button(G, -G, Q, Glyph.TEXT, "Esc", "Выйти из показа", Action.ESC),
            ),
            listOf(
                Button(0f, 0f, C, Glyph.TEXT, "⌘ Tab", "Сменить приложение", Action.APPS,
                    "Alt Tab"),
                Button(-D, 0f, R, Glyph.TEXT, "‹", "Стол слева", Action.SPACE_LEFT),
                Button(D, 0f, R, Glyph.TEXT, "›", "Стол справа", Action.SPACE_RIGHT),
                Button(0f, -D, R, Glyph.TEXT, "▦", "Все окна", Action.OVERVIEW),
                Button(0f, D, R, Glyph.TEXT, "▭", "Рабочий стол", Action.DESKTOP),
                Button(-G, -G, Q, Glyph.TEXT, "✂", "Снимок экрана", Action.SCREENSHOT),
                Button(G, -G, Q, Glyph.TEXT, "🔒", "Заблокировать", Action.LOCK),
                Button(-G, G, Q, Glyph.TEXT, "⌕", "Поиск", Action.SEARCH),
                Button(G, G, Q, Glyph.TEXT, "✕", "Закрыть вкладку", Action.CLOSE_TAB),
            ),
        )
    }
}
