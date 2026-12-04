package com.ginkage.wearmouse.ui.round

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.input.MouseAction
import com.ginkage.wearmouse.input.MouseController
import com.ginkage.wearmouse.input.SettingsUtil
import com.ginkage.wearmouse.ui.devices.NotificationService
import com.ginkage.wearmouse.ui.devices.WelcomeActivity

/**
 * Round main screen: a ring that lights up when a computer is connected, a big mouse in the
 * middle (tap = click, double tap = double click, long press = right click — all configurable),
 * "devices" on top and "settings" at the bottom. The cursor follows the wrist while this screen is
 * open.
 */
class RoundMouseActivity : Activity() {

    private val hidDataSender = HidDataSender.getInstance()
    private lateinit var settings: SettingsUtil
    private lateinit var controller: MouseController
    private lateinit var ring: RingView
    private lateinit var mouse: ImageView
    private lateinit var status: TextView
    private var connected = false

    private val handler = Handler(Looper.getMainLooper())
    private var downAt = 0L
    private var longFired = false
    private var fingerDown = false
    private var pendingSingle: Runnable? = null
    private var lastTapAt = 0L
    private var lastInstantTap = 0L

    private val longPress = Runnable {
        // Hold the mouse: turn the watch mouse off/on, so the computer's own mouse can be used.
        longFired = true
        controller.setUserPaused(!controller.isUserPaused())
        mouse.performHapticFeedback(
            HapticFeedbackConstants.LONG_PRESS,
            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
        )
        updateUi()
    }

    private val listener =
        object : HidDataSender.ProfileListener {
            override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
                connected = state == BluetoothProfile.STATE_CONNECTED
                if (connected) {
                    settings.putString(SettingsUtil.LAST_DEVICE, device.address)
                }
                if (state != BluetoothProfile.STATE_DISCONNECTED) {
                    // Foreground service keeps the HID registration alive while the
                    // screen is off or another screen is open.
                    val i = NotificationService.buildIntent(device.name, state)
                    i.setClass(this@RoundMouseActivity, NotificationService::class.java)
                    startService(i)
                }
                updateUi()
            }

            override fun onAppStatusChanged(registered: Boolean) {
                if (registered) {
                    connected = hidDataSender.isConnected()
                    if (!connected) {
                        connectLast()
                    }
                }
                updateUi()
            }

            override fun onServiceStateChanged(proxy: BluetoothProfile?) {}
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        settings = SettingsUtil(this)
        askPermissions()

        val root = FrameLayout(this)
        root.setBackgroundColor(BG)
        ring = RingView(this)
        root.addView(ring, FrameLayout.LayoutParams(-1, -1))

        val size = resources.displayMetrics.widthPixels
        val icon = size / 9

        val devices = icon(R.drawable.ic_round_devices, SAGE)
        var lp = FrameLayout.LayoutParams(
            icon * 2, icon * 2, Gravity.CENTER_HORIZONTAL or Gravity.TOP
        )
        lp.topMargin = size / 12
        devices.setPadding(icon / 2, icon / 2, icon / 2, icon / 2)
        devices.setOnClickListener { startActivity(Intent(this, WelcomeActivity::class.java)) }
        devices.contentDescription = "Устройства"
        root.addView(devices, lp)

        val gear = icon(R.drawable.ic_round_settings, SAGE)
        lp = FrameLayout.LayoutParams(
            icon * 2, icon * 2, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
        )
        lp.bottomMargin = size / 12
        gear.setPadding(icon / 2, icon / 2, icon / 2, icon / 2)
        gear.setOnClickListener {
            startActivity(Intent(this, RoundSettingsActivity::class.java))
        }
        gear.contentDescription = "Настройки"
        root.addView(gear, lp)

        val deck = icon(R.drawable.ic_round_deck, SAGE)
        lp = FrameLayout.LayoutParams(
            icon * 2, icon * 2, Gravity.START or Gravity.CENTER_VERTICAL
        )
        lp.leftMargin = size / 22
        deck.setPadding(icon / 2, icon / 2, icon / 2, icon / 2)
        deck.setOnClickListener { startActivity(Intent(this, DeckActivity::class.java)) }
        deck.contentDescription = "Кнопки"
        root.addView(deck, lp)

        mouse = ImageView(this)
        mouse.setImageResource(R.drawable.mouse_hero)
        mouse.scaleType = ImageView.ScaleType.FIT_CENTER
        lp = FrameLayout.LayoutParams(size * 2 / 5, size * 2 / 5, Gravity.CENTER)
        root.addView(mouse, lp)

        status = TextView(this)
        status.setTextColor(SAGE)
        status.textSize = 11f
        status.gravity = Gravity.CENTER
        status.visibility = View.GONE
        root.addView(status, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))

        // The whole middle of the screen is the click pad. Own tap detection: the finger may
        // slide a little while the arm moves, which a normal GestureDetector rejects as a swipe.
        ring.setOnTouchListener { _, e -> onPadTouch(e) }

        setContentView(root)

        controller = MouseController(
            this,
            object : MouseController.Ui {
                override fun onDeviceDisconnected() {
                    finishIfGone()
                }
            }
        )
        controller.onCreate(this)
        controller.setDragListener {
            // Buzz on grab and on drop; the mouse stays dark while the button is held.
            getSystemService(Vibrator::class.java)?.vibrate(
                if (controller.isDragging()) {
                    VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE)
                } else {
                    VibrationEffect.createWaveform(longArrayOf(0, 50, 80, 50), -1)
                }
            )
            updateUi()
        }
        hidDataSender.register(this, listener)
        if (settings.getInt(SettingsUtil.INTRO_SHOWN) == 0) {
            startActivity(Intent(this, IntroActivity::class.java))
        }
    }

    private fun onPadTouch(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downAt = e.eventTime
                longFired = false
                controller.touchDown()
                fingerDown = true
                updateUi()
                handler.postDelayed(longPress, LONG_MS)
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPress)
                if (!longFired && !controller.isUserPaused() &&
                    e.eventTime - downAt <= TAP_MAX_MS
                ) {
                    onTap(e.eventTime)
                }
                controller.touchUp()
                fingerDown = false
                updateUi()
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPress)
                controller.touchUp()
                fingerDown = false
                updateUi()
            }
        }
        return true
    }

    private fun onTap(t: Long) {
        val single = settings.getInt(SettingsUtil.TAP_ACTION)
        val dbl = settings.getInt(SettingsUtil.DOUBLE_TAP_ACTION)
        if (single == MouseAction.LEFT_CLICK && dbl == MouseAction.DOUBLE_CLICK) {
            // Instant click. A second tap soon after becomes a real double click, even when the
            // fingers are slower than the computer's double-click interval.
            val gap = t - lastInstantTap
            if (gap > 350 && gap < 800) {
                lastInstantTap = 0
                act(SettingsUtil.DOUBLE_TAP_ACTION)
            } else {
                lastInstantTap = t
                act(SettingsUtil.TAP_ACTION)
            }
            return
        }
        val pending = pendingSingle
        if (pending != null && t - lastTapAt <= DOUBLE_GAP_MS) {
            handler.removeCallbacks(pending)
            pendingSingle = null
            act(SettingsUtil.DOUBLE_TAP_ACTION)
            return
        }
        lastTapAt = t
        val delayedSingle = Runnable {
            pendingSingle = null
            act(SettingsUtil.TAP_ACTION)
        }
        pendingSingle = delayedSingle
        handler.postDelayed(delayedSingle, DOUBLE_GAP_MS)
    }

    private fun finishIfGone() {
        connected = false
        updateUi()
    }

    private fun act(key: String) {
        Log.d("RoundMouse", "gesture $key -> action ${settings.getInt(key)}")
        controller.perform(settings.getInt(key))
        mouse.performHapticFeedback(
            HapticFeedbackConstants.VIRTUAL_KEY,
            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
        )
        mouse.animate().scaleX(0.9f).scaleY(0.9f).setDuration(60)
            .withEndAction { mouse.animate().scaleX(1f).scaleY(1f).setDuration(80) }
        updateUi()
    }

    private fun icon(res: Int, tint: Int): ImageView {
        val v = ImageView(this)
        v.setImageResource(res)
        v.setColorFilter(tint)
        return v
    }

    private fun connectLast() {
        val last = settings.getString(SettingsUtil.LAST_DEVICE)
        try {
            val a = getSystemService(BluetoothManager::class.java)?.adapter ?: return
            var target: BluetoothDevice? = if (last != null) a.getRemoteDevice(last) else null
            if (target == null) {
                // First run: pick a paired computer.
                target = a.bondedDevices.firstOrNull {
                    it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.COMPUTER
                }
            }
            if (target == null) {
                return
            }
            hidDataSender.requestConnect(target)
        } catch (e: RuntimeException) {
            // Permission missing or bad address: user can connect from the devices screen.
        }
    }

    private fun updateUi() {
        val ready = ::controller.isInitialized
        val paused = ready && controller.isUserPaused()
        val dragging = ready && controller.isDragging()
        ring.setColor(if (connected && !paused) AMBER else DIM)
        // Dark mouse while pressed, paused or not connected; white when ready (like WowMouse).
        val dark = fingerDown || paused || !connected || dragging
        Log.d(
            "RoundMouse",
            "ui connected=$connected paused=$paused finger=$fingerDown drag=$dragging"
        )
        mouse.setImageResource(if (dark) R.drawable.mouse_hero_pressed else R.drawable.mouse_hero)
        mouse.alpha = if (!connected) 0.6f else 1f
        status.text = when {
            !connected -> "Не подключено"
            paused -> "Выключено\nудерживайте, чтобы включить"
            else -> ""
        }
    }

    private fun askPermissions() {
        val perms = arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE
        )
        if (perms.any { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) {
            requestPermissions(perms, 1)
        }
    }

    override fun onStart() {
        super.onStart()
        controller.onStart()
    }

    override fun onResume() {
        super.onResume()
        controller.reloadSettings()
        connected = hidDataSender.isConnected()
        updateUi()
    }

    override fun onStop() {
        controller.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        hidDataSender.unregister(this, listener)
        controller.onDestroy(this)
        super.onDestroy()
    }

    override fun onGenericMotionEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_SCROLL) {
            val v = ev.getAxisValue(MotionEvent.AXIS_SCROLL)
            if (!controller.isUserPaused()) {
                controller.onRotaryInput(-v * 2)
            }
            return true
        }
        return super.onGenericMotionEvent(ev)
    }

    /** Full-screen ring drawn along the round edge. */
    internal class RingView(c: Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)

        init {
            p.style = Paint.Style.STROKE
            p.color = DIM
        }

        fun setColor(color: Int) {
            p.color = color
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val w = minOf(width, height).toFloat()
            val stroke = w / 40f
            p.strokeWidth = stroke
            canvas.drawCircle(width / 2f, height / 2f, w / 2f - stroke / 2f - 1, p)
        }
    }

    companion object {
        // Shared palette of WristEyes, DropBuddy and Air Move: amber and sage on black.
        internal val AMBER = Color.rgb(232, 165, 75)
        internal val SAGE = Color.rgb(163, 173, 133)
        internal val TITLE = Color.rgb(238, 235, 221)
        internal val BG = Color.BLACK
        internal val SURFACE = Color.rgb(32, 35, 26)
        internal val DIM = Color.rgb(74, 80, 62)

        private const val TAP_MAX_MS = 450L
        private const val LONG_MS = 650L
        private const val DOUBLE_GAP_MS = 320L
    }
}
