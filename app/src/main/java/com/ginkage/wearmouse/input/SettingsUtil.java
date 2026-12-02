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

package com.ginkage.wearmouse.input;

import static com.google.common.base.Preconditions.checkNotNull;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.annotation.StringDef;
import com.ginkage.wearmouse.input.MouseSensorListener.HandMode;
import com.google.common.collect.ImmutableMap;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.Map;

/** Helper class to wrap various Settings. */
public class SettingsUtil {

    private static final String SETTINGS_PREF = "com.ginkage.wearmouse.SETTINGS";

    /** These constants correspond to the various preferences in the Settings menu. */
    @Retention(RetentionPolicy.SOURCE)
    @StringDef({
        SettingKey.CALIBRATION,
        SettingKey.MOUSE_HAND,
        SettingKey.CURSOR_8_WAY,
        SettingKey.REDUCED_RATE,
        SettingKey.STABILIZE,
        SettingKey.STAY_CONNECTED,
        SettingKey.FLICK_CLICK,
        SettingKey.PALM_SLIDES,
        SettingKey.CURSOR_ON
    })
    public @interface SettingKey {
        String CALIBRATION = "pref_settingCalibration";
        String MOUSE_HAND = "pref_settingMouseHand";
        String CURSOR_8_WAY = "pref_settingCursor8Way";
        String REDUCED_RATE = "pref_settingReducedRate";
        String STABILIZE = "pref_settingStabilize";
        String STAY_CONNECTED = "pref_settingStayConnected";
        String FLICK_CLICK = "pref_settingFlickClick";
        String PALM_SLIDES = "pref_settingPalmSlides";
        String CURSOR_ON = "pref_settingCursorOn";
    }

    private static final Map<String, Boolean> defaults =
            new ImmutableMap.Builder<String, Boolean>()
                    .put(SettingKey.CALIBRATION, false)
                    .put(SettingKey.CURSOR_8_WAY, false)
                    .put(SettingKey.REDUCED_RATE, false)
                    .put(SettingKey.STABILIZE, false)
                    .put(SettingKey.STAY_CONNECTED, true)
                    .put(SettingKey.FLICK_CLICK, false)
                    .put(SettingKey.PALM_SLIDES, true)
                    .put(SettingKey.CURSOR_ON, true)
                    .build();

    private final SharedPreferences sharedPref;

    /** @param context The context to retrieve shared preferences with. */
    public SettingsUtil(Context context) {
        context = checkNotNull(context).getApplicationContext();
        sharedPref = context.getSharedPreferences(SETTINGS_PREF, Context.MODE_PRIVATE);
    }

    /**
     * Get the last used watch location.
     *
     * @return Watch location (left/right wrist, or held in hand).
     * @see MouseSensorListener
     */
    public @HandMode int getMouseHand() {
        return sharedPref.getInt(SettingKey.MOUSE_HAND, 0);
    }

    /**
     * Save the current watch location.
     *
     * @param hand Watch location (left/right wrist, or held in hand).
     * @see MouseSensorListener
     */
    public void putMouseHand(@HandMode int hand) {
        sharedPref.edit().putInt(SettingKey.MOUSE_HAND, hand).apply();
    }

    /**
     * Gets the boolean value that corresponds to the specified key.
     *
     * @param key Key in the values map.
     * @return Value that corresponds to the key.
     */
    public boolean getBoolean(@SettingKey String key) {
        return sharedPref.getBoolean(key, defaults.get(key));
    }

    /**
     * Saves the boolean value that corresponds to the specified key.
     *
     * @param key Key in the values map.
     * @param enabled Value that corresponds to the key.
     */
    public void setBoolean(@SettingKey String key, boolean enabled) {
        sharedPref.edit().putBoolean(key, enabled).apply();
    }

    // --- Round UI settings (gesture actions, sensitivity, last device) ---
    public static final String TAP_ACTION = "int_tapAction";
    public static final String DOUBLE_TAP_ACTION = "int_doubleTapAction";
    public static final String LONG_PRESS_ACTION = "int_longPressAction";
    public static final String PALM_FLIP_ACTION = "int_palmFlipAction";
    public static final String PALM_HOLD_ACTION = "int_palmHoldAction";
    public static final String PINCH_ACTION = "int_pinchAction";
    /** Sensitivity step -3..+3, 0 = default. */
    public static final String PALM_PINCH_ACTION = "int_palmPinchAction";
    public static final String SENSITIVITY = "int_sensitivity";
    /** Smoothing level 0 (off) .. 4. */
    public static final String SMOOTHING = "int_smoothing";
    public static final String INTRO_SHOWN = "int_introShown";
    public static final String LAST_DEVICE = "str_lastDevice";

    public int getInt(String key) {
        if (SMOOTHING.equals(key) && !sharedPref.contains(key)) {
            // Carry over the old on/off smoothing switch.
            return getBoolean(SettingKey.STABILIZE) ? 2 : 0;
        }
        return sharedPref.getInt(key, intDefault(key));
    }

    public void putInt(String key, int v) {
        sharedPref.edit().putInt(key, v).apply();
    }

    public String getString(String key) {
        return sharedPref.getString(key, null);
    }

    public void putString(String key, String v) {
        sharedPref.edit().putString(key, v).apply();
    }

    private static int intDefault(String key) {
        switch (key) {
            case TAP_ACTION: return MouseAction.LEFT_CLICK;
            case DOUBLE_TAP_ACTION: return MouseAction.DOUBLE_CLICK;
            case LONG_PRESS_ACTION: return MouseAction.RIGHT_CLICK;
            case PALM_FLIP_ACTION: return MouseAction.DRAG;
            case PALM_HOLD_ACTION: return MouseAction.PREV_SLIDE;
            case PINCH_ACTION: return MouseAction.LEFT_CLICK;
            case PALM_PINCH_ACTION: return MouseAction.NEXT_SLIDE;
            default: return 0;
        }
    }

    /** Cursor speed multiplier for the sensitivity step. */
    public double getSpeedFactor() {
        return Math.pow(1.35, Math.max(-2, Math.min(2, getInt(SENSITIVITY))));
    }
}
