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

import android.content.Context
import android.content.SharedPreferences
import kotlin.math.pow

/**
 * Helper class to wrap various Settings.
 *
 * @param context The context to retrieve shared preferences with.
 */
class SettingsUtil(context: Context) {

    /** These constants correspond to the various preferences in the Settings menu. */
    object SettingKey {
        const val CALIBRATION = "pref_settingCalibration"
        const val MOUSE_HAND = "pref_settingMouseHand"
        const val CURSOR_8_WAY = "pref_settingCursor8Way"
        const val REDUCED_RATE = "pref_settingReducedRate"
        const val STABILIZE = "pref_settingStabilize"
        const val STAY_CONNECTED = "pref_settingStayConnected"
        const val FLICK_CLICK = "pref_settingFlickClick"
        const val PALM_SLIDES = "pref_settingPalmSlides"
        const val CURSOR_ON = "pref_settingCursorOn"
    }

    private val sharedPref: SharedPreferences =
        context.applicationContext.getSharedPreferences(SETTINGS_PREF, Context.MODE_PRIVATE)

    /**
     * Get the last used watch location.
     *
     * @return Watch location (left/right wrist, or held in hand), see [MouseSensorListener.HandMode].
     */
    fun getMouseHand(): Int = sharedPref.getInt(SettingKey.MOUSE_HAND, 0)

    /**
     * Save the current watch location.
     *
     * @param hand Watch location (left/right wrist, or held in hand), see
     *     [MouseSensorListener.HandMode].
     */
    fun putMouseHand(hand: Int) {
        sharedPref.edit().putInt(SettingKey.MOUSE_HAND, hand).apply()
    }

    /** Gets the boolean value for one of the [SettingKey] keys. */
    fun getBoolean(key: String): Boolean = sharedPref.getBoolean(key, defaults.getValue(key))

    /** Saves the boolean value for one of the [SettingKey] keys. */
    fun setBoolean(key: String, enabled: Boolean) {
        sharedPref.edit().putBoolean(key, enabled).apply()
    }

    fun getInt(key: String): Int {
        if (SMOOTHING == key && !sharedPref.contains(key)) {
            // Carry over the old on/off smoothing switch.
            return if (getBoolean(SettingKey.STABILIZE)) 2 else 0
        }
        return sharedPref.getInt(key, intDefault(key))
    }

    fun putInt(key: String, v: Int) {
        sharedPref.edit().putInt(key, v).apply()
    }

    fun getString(key: String): String? = sharedPref.getString(key, null)

    fun putString(key: String, v: String?) {
        sharedPref.edit().putString(key, v).apply()
    }

    /** Cursor speed multiplier for the sensitivity step. */
    fun getSpeedFactor(): Double = 1.35.pow(getInt(SENSITIVITY).coerceIn(-2, 2))

    companion object {
        private const val SETTINGS_PREF = "com.ginkage.wearmouse.SETTINGS"

        private val defaults: Map<String, Boolean> = mapOf(
            SettingKey.CALIBRATION to false,
            SettingKey.CURSOR_8_WAY to false,
            SettingKey.REDUCED_RATE to false,
            SettingKey.STABILIZE to false,
            SettingKey.STAY_CONNECTED to true,
            SettingKey.FLICK_CLICK to false,
            SettingKey.PALM_SLIDES to true,
            SettingKey.CURSOR_ON to true,
        )

        // --- Round UI settings (gesture actions, sensitivity, last device) ---
        const val TAP_ACTION = "int_tapAction"
        const val DOUBLE_TAP_ACTION = "int_doubleTapAction"
        const val LONG_PRESS_ACTION = "int_longPressAction"
        const val PALM_FLIP_ACTION = "int_palmFlipAction"
        const val PALM_HOLD_ACTION = "int_palmHoldAction"
        const val PINCH_ACTION = "int_pinchAction"
        const val PALM_PINCH_ACTION = "int_palmPinchAction"
        /** Sensitivity step -3..+3, 0 = default. */
        const val SENSITIVITY = "int_sensitivity"
        /** Smoothing level 0 (off) .. 4. */
        const val SMOOTHING = "int_smoothing"
        const val INTRO_SHOWN = "int_introShown"
        const val LAST_DEVICE = "str_lastDevice"

        private fun intDefault(key: String): Int = when (key) {
            TAP_ACTION -> MouseAction.LEFT_CLICK
            DOUBLE_TAP_ACTION -> MouseAction.DOUBLE_CLICK
            LONG_PRESS_ACTION -> MouseAction.RIGHT_CLICK
            PALM_FLIP_ACTION -> MouseAction.DRAG
            PALM_HOLD_ACTION -> MouseAction.PREV_SLIDE
            PINCH_ACTION -> MouseAction.LEFT_CLICK
            PALM_PINCH_ACTION -> MouseAction.NEXT_SLIDE
            else -> 0
        }
    }
}
