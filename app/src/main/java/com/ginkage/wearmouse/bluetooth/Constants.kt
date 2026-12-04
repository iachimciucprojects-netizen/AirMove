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

import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings

/** Handy constants for the HID Report Descriptor and SDP configuration. */
internal object Constants {

    const val ID_KEYBOARD: Byte = 1
    const val ID_MOUSE: Byte = 2
    const val ID_CONSUMER: Byte = 3
    const val ID_BATTERY: Byte = 32

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    private val HIDD_REPORT_DESC = bytes(
        // Keyboard
        0x05, 0x01, // Usage page (Generic Desktop)
        0x09, 0x06, // Usage (Keyboard)
        0xA1, 0x01, // Collection (Application)
        0x85, ID_KEYBOARD.toInt(), //    Report ID
        0x05, 0x07, //       Usage page (Key Codes)
        0x19, 0xE0, //       Usage minimum (224)
        0x29, 0xE7, //       Usage maximum (231)
        0x15, 0x00, //       Logical minimum (0)
        0x25, 0x01, //       Logical maximum (1)
        0x75, 0x01, //       Report size (1)
        0x95, 0x08, //       Report count (8)
        0x81, 0x02, //       Input (Data, Variable, Absolute) ; Modifier byte
        0x75, 0x08, //       Report size (8)
        0x95, 0x01, //       Report count (1)
        0x81, 0x01, //       Input (Constant)                 ; Reserved byte
        0x75, 0x08, //       Report size (8)
        0x95, 0x06, //       Report count (6)
        0x15, 0x00, //       Logical Minimum (0)
        0x25, 0x65, //       Logical Maximum (101)
        0x05, 0x07, //       Usage page (Key Codes)
        0x19, 0x00, //       Usage Minimum (0)
        0x29, 0x65, //       Usage Maximum (101)
        0x81, 0x00, //       Input (Data, Array)              ; Key array (6 keys)
        0xC0,       // End Collection

        // Mouse
        0x05, 0x01, // Usage Page (Generic Desktop)
        0x09, 0x02, // Usage (Mouse)
        0xA1, 0x01, // Collection (Application)
        0x85, ID_MOUSE.toInt(), //    Report ID
        0x09, 0x01, //    Usage (Pointer)
        0xA1, 0x00, //    Collection (Physical)
        0x05, 0x09, //       Usage Page (Buttons)
        0x19, 0x01, //       Usage minimum (1)
        0x29, 0x03, //       Usage maximum (3)
        0x15, 0x00, //       Logical minimum (0)
        0x25, 0x01, //       Logical maximum (1)
        0x75, 0x01, //       Report size (1)
        0x95, 0x03, //       Report count (3)
        0x81, 0x02, //       Input (Data, Variable, Absolute)
        0x75, 0x05, //       Report size (5)
        0x95, 0x01, //       Report count (1)
        0x81, 0x01, //       Input (constant)                 ; 5 bit padding
        0x05, 0x01, //       Usage page (Generic Desktop)
        0x09, 0x30, //       Usage (X)
        0x09, 0x31, //       Usage (Y)
        0x09, 0x38, //       Usage (Wheel)
        0x15, 0x81, //       Logical minimum (-127)
        0x25, 0x7F, //       Logical maximum (127)
        0x75, 0x08, //       Report size (8)
        0x95, 0x03, //       Report count (3)
        0x81, 0x06, //       Input (Data, Variable, Relative)
        0xC0,       //    End Collection
        0xC0,       // End Collection

        // Media keys: one 16-bit Consumer usage (play/pause, volume...), 0 = released
        0x05, 0x0C, // Usage page (Consumer)
        0x09, 0x01, // Usage (Consumer Control)
        0xA1, 0x01, // Collection (Application)
        0x85, ID_CONSUMER.toInt(), //    Report ID
        0x15, 0x00, //    Logical minimum (0)
        0x26, 0xFF, 0x03, // Logical maximum (1023)
        0x19, 0x00, //    Usage minimum (0)
        0x2A, 0xFF, 0x03, // Usage maximum (1023)
        0x75, 0x10, //    Report size (16)
        0x95, 0x01, //    Report count (1)
        0x81, 0x00, //    Input (Data, Array)
        0xC0,       // End Collection

        // Battery
        0x05, 0x0C, // Usage page (Consumer)
        0x09, 0x01, // Usage (Consumer Control)
        0xA1, 0x01, // Collection (Application)
        0x85, ID_BATTERY.toInt(), //    Report ID
        0x05, 0x01, //    Usage page (Generic Desktop)
        0x09, 0x06, //    Usage (Keyboard)
        0xA1, 0x02, //    Collection (Logical)
        0x05, 0x06, //       Usage page (Generic Device Controls)
        0x09, 0x20, //       Usage (Battery Strength)
        0x15, 0x00, //       Logical minimum (0)
        0x26, 0xff, 0x00, // Logical maximum (255)
        0x75, 0x08, //       Report size (8)
        0x95, 0x01, //       Report count (3)
        0x81, 0x02, //       Input (Data, Variable, Absolute)
        0xC0,       //    End Collection
        0xC0,       // End Collection
    )

    private const val SDP_NAME = "Wear Input"
    private const val SDP_DESCRIPTION = "Wear OS HID Device"
    private const val SDP_PROVIDER = "Google Inc."
    private const val QOS_TOKEN_RATE = 800 // 9 bytes * 1000000 us / 11250 us
    private const val QOS_TOKEN_BUCKET_SIZE = 9
    private const val QOS_PEAK_BANDWIDTH = 0
    private const val QOS_LATENCY = 11250

    @JvmField
    val SDP_RECORD = BluetoothHidDeviceAppSdpSettings(
        SDP_NAME,
        SDP_DESCRIPTION,
        SDP_PROVIDER,
        BluetoothHidDevice.SUBCLASS1_COMBO,
        HIDD_REPORT_DESC,
    )

    @JvmField
    val QOS_OUT = BluetoothHidDeviceAppQosSettings(
        BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
        QOS_TOKEN_RATE,
        QOS_TOKEN_BUCKET_SIZE,
        QOS_PEAK_BANDWIDTH,
        QOS_LATENCY,
        BluetoothHidDeviceAppQosSettings.MAX,
    )
}
