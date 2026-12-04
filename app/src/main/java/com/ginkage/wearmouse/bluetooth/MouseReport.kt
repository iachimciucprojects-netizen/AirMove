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

/** Helper class to store the mouse state and retrieve the binary report. */
class MouseReport internal constructor() {

    private val mouseData = ByteArray(4)

    internal fun setValue(
        left: Boolean, right: Boolean, middle: Boolean, x: Int, y: Int, wheel: Int
    ): ByteArray {
        val buttons = (if (left) 1 else 0) or (if (right) 2 else 0) or (if (middle) 4 else 0)
        mouseData[0] = buttons.toByte()
        mouseData[1] = x.toByte()
        mouseData[2] = y.toByte()
        mouseData[3] = wheel.toByte()
        return mouseData
    }

    internal fun getReport(): ByteArray = mouseData

    /** Interface to send the Mouse data with. */
    fun interface MouseDataSender {
        /**
         * Send the Mouse data to the connected HID Host device.
         *
         * @param left Left mouse button press state.
         * @param right Right mouse button press state.
         * @param middle Middle mouse button (a.k.a. wheel) press state.
         * @param dX Mouse movement along X axis since the last event.
         * @param dY Mouse movement along Y axis since the last event.
         * @param dWheel Mouse wheel rotation since the last event.
         */
        fun sendMouse(left: Boolean, right: Boolean, middle: Boolean, dX: Int, dY: Int, dWheel: Int)
    }
}
