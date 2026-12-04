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

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothProfile
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.Executor

/** Helper class that holds all data about the HID Device's SDP record and wraps data sending. */
class HidDeviceApp :
    MouseReport.MouseDataSender,
    KeyboardReport.KeyboardDataSender,
    BatteryReport.BatteryDataSender {

    /** Used to call back when a device connection state has changed. */
    interface DeviceStateListener {
        /**
         * Callback that receives the new device connection state (main thread).
         *
         * @param device Device that was connected or disconnected.
         * @param state New connection state, see [BluetoothProfile.EXTRA_STATE].
         */
        fun onConnectionStateChanged(device: BluetoothDevice, state: Int)

        /** Callback that receives the app unregister event (main thread). */
        fun onAppStatusChanged(registered: Boolean)
    }

    private val mouseReport = MouseReport()
    private val keyboardReport = KeyboardReport()
    private val batteryReport = BatteryReport()
    private val mainThreadHandler = Handler(Looper.getMainLooper())

    private var device: BluetoothDevice? = null
    private var deviceStateListener: DeviceStateListener? = null
    private var lastReportZero = false

    private var inputHost: BluetoothHidDevice? = null
    private var registered = false

    /** Callback to receive the HID Device's SDP record state. Invoked on a binder thread. */
    private val callback =
        object : BluetoothHidDevice.Callback() {
            override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
                super.onAppStatusChanged(pluggedDevice, registered)
                this@HidDeviceApp.registered = registered
                this@HidDeviceApp.onAppStatusChanged(registered)
            }

            override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
                super.onConnectionStateChanged(device, state)
                this@HidDeviceApp.onConnectionStateChanged(device, state)
            }

            override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
                super.onGetReport(device, type, id, bufferSize)
                val host = inputHost ?: return
                if (type != BluetoothHidDevice.REPORT_TYPE_INPUT) {
                    host.reportError(device, BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ)
                } else if (!replyReport(device, type, id)) {
                    host.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID)
                }
            }

            override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray) {
                super.onSetReport(device, type, id, data)
                inputHost?.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
            }
        }

    /**
     * Register the HID Device's SDP record.
     *
     * @param inputHost Interface for managing the paired HID Host devices and sending the data.
     */
    internal fun registerApp(inputHost: BluetoothProfile) {
        val host = inputHost as BluetoothHidDevice
        this.inputHost = host
        register(host)
        // If our previous process was killed while registered (an app update, a force stop), the
        // Bluetooth stack can keep that stale registration and silently ignore this one. Clear it
        // and register again when no confirmation arrives.
        mainThreadHandler.removeCallbacks(staleRegistrationCheck)
        mainThreadHandler.removeCallbacks(stuckCheck)
        mainThreadHandler.postDelayed(staleRegistrationCheck, STALE_REGISTRATION_MS)
    }

    /** Called on the main thread when the Bluetooth stack keeps refusing to register us. */
    var onRegistrationStuck: (() -> Unit)? = null

    private val staleRegistrationCheck = Runnable {
        val host = inputHost ?: return@Runnable
        if (registered) return@Runnable
        Log.w(TAG, "No registration callback, clearing a stale HID registration")
        host.unregisterApp()
        register(host)
        mainThreadHandler.postDelayed(stuckCheck, STALE_REGISTRATION_MS)
    }

    // The stale registration sometimes never clears; only restarting Bluetooth helps then.
    private val stuckCheck = Runnable {
        if (inputHost != null && !registered) onRegistrationStuck?.invoke()
    }

    private fun register(host: BluetoothHidDevice) {
        host.registerApp(
            Constants.SDP_RECORD, null, Constants.QOS_OUT, Executor { it.run() }, callback)
    }

    /** Unregister the HID Device's SDP record. */
    internal fun unregisterApp() {
        mainThreadHandler.removeCallbacks(staleRegistrationCheck)
        mainThreadHandler.removeCallbacks(stuckCheck)
        if (registered) {
            inputHost?.unregisterApp()
        }
        inputHost = null
    }

    /**
     * Start listening for device connection state changes.
     *
     * @param listener Callback that will receive the new device connection state.
     */
    internal fun registerDeviceListener(listener: DeviceStateListener) {
        deviceStateListener = listener
    }

    /** Stop listening for device connection state changes. */
    internal fun unregisterDeviceListener() {
        deviceStateListener = null
    }

    /**
     * Notify that we have a new HID Host to send the data to.
     *
     * @param device New device or `null` if we should stop sending any data.
     */
    fun setDevice(device: BluetoothDevice?) {
        this.device = device
    }

    // Called on a worker thread.
    override fun sendMouse(
        left: Boolean, right: Boolean, middle: Boolean, dX: Int, dY: Int, dWheel: Int
    ) {
        // Store the current values in case the host will try to read them with a GET_REPORT call.
        val report = mouseReport.setValue(left, right, middle, dX, dY, dWheel)
        val host = inputHost
        val device = device
        if (host != null && device != null) {
            // Check if there is any data to send at all. Save power by skipping zero reports.
            val isZeroReport = report.all { it.toInt() == 0 }

            // Allow sending one zero report to release the buttons, but no more than that.
            if (!isZeroReport || !lastReportZero) {
                host.sendReport(device, Constants.ID_MOUSE.toInt(), report)
            }
            lastReportZero = isZeroReport
        }
    }

    // Called on a worker thread.
    override fun sendKeyboard(
        modifier: Int, key1: Int, key2: Int, key3: Int, key4: Int, key5: Int, key6: Int
    ) {
        // Store the current values in case the host will try to read them with a GET_REPORT call.
        val report = keyboardReport.setValue(modifier, key1, key2, key3, key4, key5, key6)
        val host = inputHost
        val device = device
        if (host != null && device != null) {
            host.sendReport(device, Constants.ID_KEYBOARD.toInt(), report)
        }
    }

    private val consumerReport = ByteArray(2)

    /** Media key: [usage] from the Consumer page, 0 releases it. Called on a worker thread. */
    fun sendConsumer(usage: Int) {
        consumerReport[0] = (usage and 0xff).toByte()
        consumerReport[1] = (usage shr 8 and 0xff).toByte()
        val host = inputHost
        val device = device
        if (host != null && device != null) {
            host.sendReport(device, Constants.ID_CONSUMER.toInt(), consumerReport)
        }
    }

    override fun sendBatteryLevel(level: Float) {
        // Store the current values in case the host will try to read them with a GET_REPORT call.
        val report = batteryReport.setValue(level)
        val host = inputHost
        val device = device
        if (host != null && device != null) {
            host.sendReport(device, Constants.ID_BATTERY.toInt(), report)
        }
    }

    private fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
        mainThreadHandler.post { deviceStateListener?.onConnectionStateChanged(device, state) }
    }

    private fun onAppStatusChanged(registered: Boolean) {
        mainThreadHandler.post { deviceStateListener?.onAppStatusChanged(registered) }
    }

    private fun replyReport(device: BluetoothDevice, type: Byte, id: Byte): Boolean {
        val report = getReport(id) ?: return false
        inputHost?.replyReport(device, type, id, report)
        return true
    }

    private fun getReport(id: Byte): ByteArray? =
        when (id) {
            Constants.ID_KEYBOARD -> keyboardReport.getReport()
            Constants.ID_MOUSE -> mouseReport.getReport()
            Constants.ID_CONSUMER -> consumerReport
            Constants.ID_BATTERY -> batteryReport.getReport()
            else -> {
                Log.e(TAG, "Invalid report ID requested: $id")
                null
            }
        }

    companion object {
        private const val TAG = "HidDeviceApp"
        private const val STALE_REGISTRATION_MS = 1500L
    }
}
