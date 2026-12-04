/*
 * Copyright 2018 Google LLC All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.ginkage.wearmouse.input

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.MotionEvent
import android.view.Surface
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.input.MouseSensorListener.MouseButton
import com.ginkage.wearmouse.input.SettingsUtil.SettingKey
import com.ginkage.wearmouse.sensors.SensorService
import com.ginkage.wearmouse.sensors.SensorServiceConnection

/**
 * Controls the sensor-based Mouse input behaviour for the corresponding UI.
 *
 * @param context Activity this controller is bound to.
 * @param ui Callback for receiving the UI updates.
 */
class MouseController(context: Context, private val ui: Ui) {

    /** Callback for the UI. */
    fun interface Ui {
        /** Called when the connection with the current device has been lost. */
        fun onDeviceDisconnected()
    }

    private val profileListener =
        object : HidDataSender.ProfileListener {
            override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
                if (state == BluetoothProfile.STATE_DISCONNECTED) {
                    ui.onDeviceDisconnected()
                }
            }

            override fun onAppStatusChanged(registered: Boolean) {
                if (!registered) {
                    ui.onDeviceDisconnected()
                }
            }

            override fun onServiceStateChanged(proxy: BluetoothProfile?) {}
        }

    /** Left button held down by the DRAG action. */
    private var dragging = false
    private var dragListener: Runnable? = null
    /** User-chosen pause (from a gesture or the screen). */
    private var userPaused = false
    private var palmTilted = false

    private val settings = SettingsUtil(context)
    private val hidDataSender: HidDataSender = HidDataSender.getInstance()
    private val vibrator: Vibrator? = context.getSystemService(Vibrator::class.java)
    private val sensorListener = MouseSensorListener(hidDataSender)
    private val connection = SensorServiceConnection(context, ::onServiceConnected)
    private val flickDetector = PinchDetector(context, ::onPinch)
    private val palmDetector =
        PalmFlipDetector(
            context,
            object : PalmFlipDetector.Listener {
                override fun onTilt(tilted: Boolean) {
                    palmTilted = tilted
                    applyPause()
                }

                override fun onSlide(next: Boolean) {
                    if (userPaused) {
                        return
                    }
                    buzz()
                    perform(
                        settings.getInt(
                            if (next) SettingsUtil.PALM_FLIP_ACTION
                            else SettingsUtil.PALM_HOLD_ACTION
                        )
                    )
                }
            },
        )
    private val handler = Handler(Looper.getMainLooper())

    /**
     * Should be called in the Activity's (or Fragment's) onCreate() method.
     *
     * @param context The context to register listener with.
     */
    fun onCreate(context: Context) {
        sensorListener.onCreate()
        hidDataSender.register(context, profileListener)
    }

    /** Should be called in the Activity's (or Fragment's) onStart() method. */
    fun onStart() {
        connection.bind()
        if (settings.getBoolean(SettingKey.FLICK_CLICK)) {
            flickDetector.start()
        }
        if (settings.getBoolean(SettingKey.PALM_SLIDES)) {
            palmDetector.start()
        }
    }

    /** Should be called in the Activity's (or Fragment's) onStop() method. */
    fun onStop() {
        setDragging(false)
        flickDetector.stop()
        palmDetector.stop()
        connection.unbind()
    }

    /**
     * Should be called in the Activity's (or Fragment's) onDestroy() method.
     *
     * @param context The context to unregister listener with.
     */
    fun onDestroy(context: Context) {
        hidDataSender.unregister(context, profileListener)
    }

    /**
     * Should be called from a Mouse Button View's OnTouchListener callback.
     *
     * @param event Touch event to react to.
     * @param leftButton `true` if the event came from the Left mouse button, `false` if it was from
     *     the right one.
     */
    fun onTouch(event: MotionEvent, leftButton: Boolean) {
        val action = event.actionMasked
        val button = if (leftButton) MouseButton.LEFT else MouseButton.RIGHT
        if (action == MotionEvent.ACTION_DOWN) {
            sendButtonEvent(button, true)
        } else if (action == MotionEvent.ACTION_UP) {
            sendButtonEvent(button, false)
        }
    }

    /**
     * Should be called when an RSB event is detected.
     *
     * @param delta Movement of the Mouse Wheel.
     */
    fun onRotaryInput(delta: Float) {
        sensorListener.sendMouseMove(0.0, 0.0, delta.toDouble())
    }

    /** Sends a Left Mouse Button "down" event. */
    fun leftClickAndHold() {
        sendButtonEvent(MouseButton.LEFT, true)
    }

    /** Sends a Right Mouse Button "down" event. */
    fun rightClickAndHold() {
        sendButtonEvent(MouseButton.RIGHT, true)
    }

    private fun onPinch(start: Long) {
        if (userPaused) {
            return // watch mouse is off
        }
        if (palmDetector.isPalmUp()) {
            // Pinch with the palm up has its own action.
            palmDetector.consume()
            perform(settings.getInt(SettingsUtil.PALM_PINCH_ACTION))
        } else if (sensorListener.flickClick(start)) {
            perform(settings.getInt(SettingsUtil.PINCH_ACTION))
        }
    }

    fun isDragging(): Boolean = dragging

    private fun setDragging(d: Boolean) {
        if (dragging == d) {
            return
        }
        dragging = d
        sendButtonEvent(MouseButton.LEFT, d)
        dragListener?.run()
    }

    /** Called on the main thread whenever dragging starts or stops. */
    fun setDragListener(r: Runnable?) {
        dragListener = r
    }

    fun isUserPaused(): Boolean = userPaused

    fun setUserPaused(p: Boolean) {
        userPaused = p
        if (p) {
            setDragging(false) // never leave the button stuck while the watch is off
        }
        applyPause()
    }

    /** Cursor stops when paused by the user, while the wrist is turned, or when turned off. */
    private fun applyPause() {
        sensorListener.setPaused(
            userPaused || palmTilted || !settings.getBoolean(SettingKey.CURSOR_ON)
        )
    }

    /** Re-reads sensitivity, hand and smoothing from settings. */
    fun reloadSettings() {
        sensorListener.setSpeed(settings.getSpeedFactor())
        sensorListener.setHand(settings.getMouseHand())
        sensorListener.setSmoothing(settings.getInt(SettingsUtil.SMOOTHING))
        applyPause()
    }

    /** Hold the cursor still while a finger is on the screen. */
    fun touchDown() {
        sensorListener.freezeForTap()
    }

    fun touchUp() {
        sensorListener.releaseTapFreeze()
    }

    /** Short buzz so the wearer feels that a wrist gesture was recognised. */
    private fun buzz() {
        vibrator?.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    /** Runs a [MouseAction]. */
    fun perform(action: Int) {
        when (action) {
            MouseAction.LEFT_CLICK -> click(MouseButton.LEFT)
            MouseAction.DOUBLE_CLICK -> {
                click(MouseButton.LEFT)
                handler.postDelayed({ click(MouseButton.LEFT) }, 120)
            }
            MouseAction.RIGHT_CLICK -> click(MouseButton.RIGHT)
            MouseAction.MIDDLE_CLICK -> middleClick()
            MouseAction.NEXT_SLIDE -> pressKey(KEY_RIGHT_ARROW)
            MouseAction.PREV_SLIDE -> pressKey(KEY_LEFT_ARROW)
            MouseAction.SPACE -> pressKey(0x2C)
            MouseAction.ENTER -> pressKey(0x28)
            MouseAction.ESCAPE -> pressKey(0x29)
            MouseAction.PAUSE -> setUserPaused(!userPaused)
            MouseAction.DRAG -> setDragging(!dragging)
        }
    }

    /** Press, hold ~50 ms (so the computer surely registers it), release. */
    private fun click(button: Int) {
        sendButtonEvent(button, true)
        handler.postDelayed({ sendButtonEvent(button, false) }, 50)
    }

    /** Sends two quick left clicks. */
    fun doubleClick() {
        sensorListener.doubleClick()
    }

    /** Presses and releases one keyboard key (HID usage ID). */
    private fun pressKey(key: Int) {
        hidDataSender.sendKeyboard(0, key, 0, 0, 0, 0, 0)
        handler.postDelayed({ hidDataSender.sendKeyboard(0, 0, 0, 0, 0, 0, 0) }, 40)
    }

    /** Sends a Middle Mouse Button "down" event immediately followed by an "up" event. */
    fun middleClick() {
        sendButtonEvent(MouseButton.MIDDLE, true)
        sendButtonEvent(MouseButton.MIDDLE, false)
    }

    /**
     * Sets the current watch location.
     *
     * @param hand Hand index, one of [MouseSensorListener.HandMode].
     */
    fun setMouseHand(hand: Int) {
        settings.putMouseHand(hand)
        sensorListener.setHand(hand)
    }

    /**
     * Get the last used watch location from the last time.
     *
     * @return Hand index, one of [MouseSensorListener.HandMode].
     */
    fun getMouseHand(): Int = settings.getMouseHand()

    private fun onServiceConnected(service: SensorService) {
        sensorListener.setLefty(isLefty(service.applicationContext))
        sensorListener.setHand(settings.getMouseHand())
        sensorListener.setSmoothing(settings.getInt(SettingsUtil.SMOOTHING))
        sensorListener.setSpeed(settings.getSpeedFactor())
        applyPause()
        service.startInput(sensorListener, settings.getBoolean(SettingKey.REDUCED_RATE))
    }

    private fun isLefty(context: Context): Boolean =
        Settings.System.getInt(
            context.contentResolver,
            Settings.System.USER_ROTATION,
            Surface.ROTATION_0,
        ) == Surface.ROTATION_180

    private fun sendButtonEvent(button: Int, state: Boolean) {
        sensorListener.sendButtonEvent(button, state)
    }

    companion object {
        /** USB HID usage IDs for the arrow keys. */
        private const val KEY_RIGHT_ARROW = 0x4F
        private const val KEY_LEFT_ARROW = 0x50
    }
}
