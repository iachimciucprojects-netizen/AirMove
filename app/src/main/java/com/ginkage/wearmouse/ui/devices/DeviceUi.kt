package com.ginkage.wearmouse.ui.devices

import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Colours shared with the round mouse/settings screens. */
internal object DeviceColors {
    val PURPLE = Color.rgb(108, 99, 255)
    val PURPLE_LIGHT = Color.rgb(139, 124, 255)
    val BG = Color.rgb(20, 15, 50)
    val SURFACE = Color.rgb(46, 34, 110)
    val DIM = Color.rgb(90, 84, 130)
    val TITLE = Color.rgb(237, 233, 254)
}

/** Scrollable centred column of pill rows, laid out for the round screen like RoundSettingsActivity. */
internal class RoundColumn(private val activity: Activity) {
    val column = LinearLayout(activity)
    val scroll = ScrollView(activity)

    init {
        val w = activity.resources.displayMetrics.widthPixels
        column.orientation = LinearLayout.VERTICAL
        column.gravity = Gravity.CENTER_HORIZONTAL
        column.setPadding(w / 10, w / 7, w / 10, w / 4)
        scroll.setBackgroundColor(DeviceColors.BG)
        scroll.addView(column)
        // Focus lets the rotary crown scroll the list.
        scroll.isFocusable = true
        scroll.isFocusableInTouchMode = true
    }

    fun clear() = column.removeAllViews()

    fun title(t: String) {
        val v = text(t, 20f, DeviceColors.TITLE, bold = true)
        v.setPadding(0, 0, 0, dp(6))
        column.addView(v)
    }

    fun caption(t: String, color: Int = DeviceColors.PURPLE_LIGHT) {
        val v = text(t, 14f, color, bold = false)
        v.setPadding(0, dp(10), 0, dp(4))
        column.addView(v)
    }

    /** Plain left-aligned block of small text, e.g. the license. */
    fun body(t: String) {
        val v = text(t, 12f, Color.WHITE, bold = false)
        v.gravity = Gravity.START
        v.setPadding(dp(4), dp(8), dp(4), 0)
        column.addView(v)
    }

    /** A full-width pill row with an optional second line; disabled rows are dimmed and inert. */
    fun row(
        label: String,
        summary: String? = null,
        enabled: Boolean = true,
        onLongClick: (() -> Unit)? = null,
        onClick: (() -> Unit)? = null,
    ) {
        val r = LinearLayout(activity)
        r.orientation = LinearLayout.VERTICAL
        r.setPadding(dp(16), dp(12), dp(14), dp(12))
        r.background = pill(DeviceColors.SURFACE)
        val t = text(label, 15f, Color.WHITE, bold = true)
        t.gravity = Gravity.START
        r.addView(t)
        if (summary != null) {
            val s = text(summary, 13f, DeviceColors.PURPLE_LIGHT, bold = false)
            s.gravity = Gravity.START
            r.addView(s)
        }
        if (enabled) {
            onClick?.let { click -> r.setOnClickListener { click() } }
            onLongClick?.let { longClick ->
                r.setOnLongClickListener {
                    longClick()
                    true
                }
            }
        } else {
            r.alpha = 0.5f
        }
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(6)
        column.addView(r, lp)
    }

    fun text(t: String, size: Float, color: Int, bold: Boolean): TextView {
        val v = TextView(activity)
        v.text = t
        v.textSize = size
        v.setTextColor(color)
        v.gravity = Gravity.CENTER
        if (bold) {
            v.typeface = Typeface.DEFAULT_BOLD
        }
        return v
    }

    fun dp(v: Int): Int = (v * activity.resources.displayMetrics.density).toInt()

    private fun pill(color: Int) = GradientDrawable().apply {
        cornerRadius = dp(30).toFloat()
        setColor(color)
    }
}

internal fun Intent.bluetoothDevice(): BluetoothDevice? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
    }

@SuppressLint("MissingPermission")
internal fun BluetoothDevice.displayName(): String = name?.takeIf { it.isNotEmpty() } ?: address

internal fun BluetoothDevice.isPhone(): Boolean =
    bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.PHONE

/** Emoji stand-ins for the old ic_bt_* preference icons, matching the emoji-prefixed round rows. */
internal fun BluetoothDevice.icon(): String =
    when (bluetoothClass?.deviceClass) {
        BluetoothClass.Device.PHONE_CELLULAR,
        BluetoothClass.Device.PHONE_SMART,
        BluetoothClass.Device.PHONE_UNCATEGORIZED -> "📱"
        BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES,
        BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET,
        BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER -> "🎧"
        BluetoothClass.Device.WEARABLE_WRIST_WATCH -> "⌚"
        BluetoothClass.Device.WEARABLE_GLASSES -> "👓"
        else -> "💻"
    }
