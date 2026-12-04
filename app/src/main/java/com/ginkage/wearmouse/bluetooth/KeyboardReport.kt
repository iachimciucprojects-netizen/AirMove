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

package com.ginkage.wearmouse.bluetooth

/** Helper class to store the keyboard state and retrieve the binary report. */
class KeyboardReport internal constructor() {

    private val keyboardData = ByteArray(8)

    internal fun setValue(
        modifier: Int, key1: Int, key2: Int, key3: Int, key4: Int, key5: Int, key6: Int
    ): ByteArray {
        keyboardData[0] = modifier.toByte()
        keyboardData[1] = 0
        keyboardData[2] = key1.toByte()
        keyboardData[3] = key2.toByte()
        keyboardData[4] = key3.toByte()
        keyboardData[5] = key4.toByte()
        keyboardData[6] = key5.toByte()
        keyboardData[7] = key6.toByte()
        return keyboardData
    }

    internal fun getReport(): ByteArray = keyboardData

    /** Interface to send the Keyboard data with. */
    fun interface KeyboardDataSender {
        /**
         * Send Keyboard data to the connected HID Host device. Up to six buttons pressed
         * simultaneously are supported (not including modifier keys).
         *
         * @param modifier Modifier keys bit mask (Ctrl/Shift/Alt/GUI).
         * @param key1 Scan code of the 1st button that is currently pressed (or 0 if none).
         * @param key2 Scan code of the 2nd button that is currently pressed (or 0 if none).
         * @param key3 Scan code of the 3rd button that is currently pressed (or 0 if none).
         * @param key4 Scan code of the 4th button that is currently pressed (or 0 if none).
         * @param key5 Scan code of the 5th button that is currently pressed (or 0 if none).
         * @param key6 Scan code of the 6th button that is currently pressed (or 0 if none).
         */
        fun sendKeyboard(
            modifier: Int, key1: Int, key2: Int, key3: Int, key4: Int, key5: Int, key6: Int)
    }
}
