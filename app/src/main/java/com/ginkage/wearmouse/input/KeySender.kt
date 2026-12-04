package com.ginkage.wearmouse.input

import android.os.Handler
import android.os.HandlerThread
import com.ginkage.wearmouse.bluetooth.HidDataSender

/**
 * Presses keys on the connected computer: key combinations from the keyboard report and media
 * keys from the consumer report. Every press is followed by a release, all on one worker thread so
 * their order is kept.
 */
class KeySender(private val hid: HidDataSender = HidDataSender.getInstance()) {

    private val thread = HandlerThread("keys").apply { start() }
    private val handler = Handler(thread.looper)
    private var heldModifier = 0

    private val releaseHeld = Runnable {
        heldModifier = 0
        hid.sendKeyboard(0, 0, 0, 0, 0, 0, 0)
    }

    /** Press and release [key] (0 = only the modifiers) with the [modifier] bit mask. */
    fun combo(modifier: Int, key: Int) {
        handler.post {
            releaseHeldNow()
            hid.sendKeyboard(modifier, key, 0, 0, 0, 0, 0)
        }
        handler.postDelayed({ hid.sendKeyboard(0, 0, 0, 0, 0, 0, 0) }, PRESS_MS)
    }

    /** Press and release a media key from the HID Consumer page. */
    fun media(usage: Int) {
        handler.post {
            releaseHeldNow()
            hid.sendConsumer(usage)
        }
        handler.postDelayed({ hid.sendConsumer(0) }, PRESS_MS)
    }

    /**
     * App switcher: keeps [modifier] (Cmd on a Mac, Alt on Windows) held and taps Tab, so taps in
     * a row walk through the open apps. The modifier is let go after a short pause, which opens
     * the chosen app.
     */
    fun switchApp(modifier: Int, back: Boolean) {
        handler.removeCallbacks(releaseHeld)
        handler.post {
            heldModifier = modifier
            val mod = if (back) modifier or Keys.SHIFT else modifier
            hid.sendKeyboard(mod, Keys.TAB, 0, 0, 0, 0, 0)
        }
        handler.postDelayed({ hid.sendKeyboard(heldModifier, 0, 0, 0, 0, 0, 0) }, PRESS_MS)
        handler.postDelayed(releaseHeld, SWITCH_HOLD_MS)
    }

    /** Let go of everything now (leaving the screen). */
    fun releaseAll() {
        handler.removeCallbacks(releaseHeld)
        handler.post(releaseHeld)
    }

    fun close() {
        releaseAll()
        thread.quitSafely()
    }

    private fun releaseHeldNow() {
        if (heldModifier != 0) {
            handler.removeCallbacks(releaseHeld)
            releaseHeld.run()
        }
    }

    companion object {
        private const val PRESS_MS = 40L
        private const val SWITCH_HOLD_MS = 1100L
    }
}

/** HID key codes and modifier bits used by the button deck. */
object Keys {
    const val CTRL = 0x01
    const val SHIFT = 0x02
    const val ALT = 0x04
    const val GUI = 0x08 // Cmd on a Mac, the Windows key on a PC

    const val A = 0x04
    const val D = 0x07
    const val L = 0x0F
    const val Q = 0x14
    const val S = 0x16
    const val W = 0x1A
    const val N4 = 0x21
    const val ENTER = 0x28
    const val ESC = 0x29
    const val TAB = 0x2B
    const val SPACE = 0x2C
    const val F3 = 0x3C
    const val F5 = 0x3E
    const val RIGHT = 0x4F
    const val LEFT = 0x50
    const val DOWN = 0x51
    const val UP = 0x52

    // HID Consumer page
    const val PLAY_PAUSE = 0xCD
    const val NEXT_TRACK = 0xB5
    const val PREV_TRACK = 0xB6
    const val MUTE = 0xE2
    const val VOLUME_UP = 0xE9
    const val VOLUME_DOWN = 0xEA
}
