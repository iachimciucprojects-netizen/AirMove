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

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.ParcelUuid
import android.util.Log

/** Wrapper for BluetoothHidDevice profile that manages paired HID Host devices. */
class HidDeviceProfile internal constructor() {

    /** Used to call back when a profile proxy connection state has changed. */
    fun interface ServiceStateListener {
        /**
         * Callback to receive the new profile proxy object.
         *
         * @param proxy Profile proxy object or `null` if the service was disconnected.
         */
        fun onServiceStateChanged(proxy: BluetoothProfile?)
    }

    private val bluetoothAdapter: BluetoothAdapter =
        requireNotNull(BluetoothAdapter.getDefaultAdapter())
    private var serviceStateListener: ServiceStateListener? = null
    private var service: BluetoothHidDevice? = null

    /**
     * Check if a device supports HID Host profile.
     *
     * @param device Device to check.
     * @return `true` if the HID Host profile is supported, `false` otherwise.
     */
    fun isProfileSupported(device: BluetoothDevice): Boolean {
        // If a device reports itself as a HID Device, then it isn't a HID Host.
        return device.uuids?.none { it == HID_UUID || it == HOGP_UUID } ?: true
    }

    /**
     * Initiate the connection to the profile proxy service.
     *
     * @param context Context that is required to establish the service connection.
     * @param listener Callback that will receive the profile proxy object.
     */
    internal fun registerServiceListener(context: Context, listener: ServiceStateListener) {
        serviceStateListener = listener
        bluetoothAdapter.getProfileProxy(
            context.applicationContext, ServiceListener(), BluetoothProfile.HID_DEVICE)
    }

    /** The connected profile proxy, or `null` while the service is not bound. */
    internal fun getProxy(): BluetoothHidDevice? = service

    /** Close the profile service connection. */
    internal fun unregisterServiceListener() {
        service?.let {
            try {
                bluetoothAdapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, it)
            } catch (t: Throwable) {
                Log.w(TAG, "Error cleaning up proxy", t)
            }
            service = null
        }
        serviceStateListener = null
    }

    /**
     * Examine the device for current connection status.
     *
     * @param device Remote Bluetooth device to examine.
     * @return A Bluetooth profile connection state.
     */
    fun getConnectionState(device: BluetoothDevice): Int =
        service?.getConnectionState(device) ?: BluetoothProfile.STATE_DISCONNECTED

    /**
     * Initiate the connection to the remote HID Host device.
     *
     * @param device Device to connect to.
     */
    internal fun connect(device: BluetoothDevice) {
        val service = service ?: return
        if (isProfileSupported(device)) {
            service.connect(device)
        }
    }

    /**
     * Close the connection with the remote HID Host device.
     *
     * @param device Device to disconnect from.
     */
    internal fun disconnect(device: BluetoothDevice) {
        val service = service ?: return
        if (isProfileSupported(device)) {
            service.disconnect(device)
        }
    }

    /**
     * Get all devices that are in the "Connected" state.
     *
     * @return Connected devices list.
     */
    internal fun getConnectedDevices(): List<BluetoothDevice> =
        service?.connectedDevices ?: ArrayList()

    /**
     * Get all devices that match one of the specified connection states.
     *
     * @param states List of states we are interested in.
     * @return List of devices that match one of the states.
     */
    internal fun getDevicesMatchingConnectionStates(states: IntArray): List<BluetoothDevice> =
        service?.getDevicesMatchingConnectionStates(states) ?: ArrayList()

    private inner class ServiceListener : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            service = proxy as BluetoothHidDevice
            val listener = serviceStateListener
            if (listener != null) {
                listener.onServiceStateChanged(service)
            } else {
                bluetoothAdapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy)
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            service = null
            serviceStateListener?.onServiceStateChanged(null)
        }
    }

    companion object {
        private const val TAG = "HidDeviceProfile"
        private val HOGP_UUID = ParcelUuid.fromString("00001812-0000-1000-8000-00805f9b34fb")
        private val HID_UUID = ParcelUuid.fromString("00001124-0000-1000-8000-00805f9b34fb")
    }
}
