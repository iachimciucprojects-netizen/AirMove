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
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.util.ArraySet
import android.util.Log
import android.widget.Toast

/**
 * Central point for enabling the HID SDP record and sending all data.
 *
 * @param hidDeviceApp HID Device App interface.
 * @param hidDeviceProfile Interface to manage paired HID Host devices.
 */
class HidDataSender private constructor(
    private val hidDeviceApp: HidDeviceApp,
    private val hidDeviceProfile: HidDeviceProfile,
) : MouseReport.MouseDataSender, KeyboardReport.KeyboardDataSender {

    /** Compound interface that listens to both device and service state changes. */
    interface ProfileListener :
        HidDeviceApp.DeviceStateListener, HidDeviceProfile.ServiceStateListener

    private object InstanceHolder {
        val INSTANCE = HidDataSender(HidDeviceApp(), HidDeviceProfile())
    }

    private val batteryReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                onBatteryChanged(intent)
            }
        }

    private val lock = Any()

    // All fields below are guarded by lock.
    private val listeners: MutableSet<ProfileListener> = ArraySet()
    private var connectedDevice: BluetoothDevice? = null
    private var waitingForDevice: BluetoothDevice? = null
    private var isAppRegistered = false

    /**
     * Ensure that the HID Device SDP record is registered and start listening for the profile proxy
     * and HID Host connection state changes. Must be called on the main thread.
     *
     * @param context Context that is required to listen for battery charge.
     * @param listener Callback that will receive the profile events.
     * @return Interface for managing the paired HID Host devices.
     */
    fun register(context: Context, listener: ProfileListener): HidDeviceProfile {
        synchronized(lock) {
            if (!listeners.add(listener)) {
                // This user is already registered
                return hidDeviceProfile
            }
            if (listeners.size > 1) {
                // There are already some users
                return hidDeviceProfile
            }

            val appContext = context.applicationContext
            hidDeviceApp.onRegistrationStuck = {
                Toast.makeText(
                    appContext,
                    "Выключите и включите Bluetooth на часах",
                    Toast.LENGTH_LONG).show()
            }
            hidDeviceProfile.registerServiceListener(appContext, profileListener)
            hidDeviceApp.registerDeviceListener(profileListener)
            appContext.registerReceiver(
                batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }
        return hidDeviceProfile
    }

    /**
     * Stop listening for the profile events. When the last listener is unregistered, the SD record
     * for HID Device will also be unregistered. Must be called on the main thread.
     *
     * @param context Context that is required to listen for battery charge.
     * @param listener Callback to unregisterDeviceListener.
     */
    fun unregister(context: Context, listener: ProfileListener) {
        synchronized(lock) {
            if (!listeners.remove(listener)) {
                // This user was removed before
                return
            }
            if (listeners.isNotEmpty()) {
                // Some users are still left
                return
            }

            context.applicationContext.unregisterReceiver(batteryReceiver)
            hidDeviceApp.unregisterDeviceListener()

            for (device in hidDeviceProfile.getConnectedDevices()) {
                hidDeviceProfile.disconnect(device)
            }

            hidDeviceApp.setDevice(null)
            hidDeviceApp.unregisterApp()

            hidDeviceProfile.unregisterServiceListener()

            connectedDevice = null
            waitingForDevice = null
        }
    }

    /**
     * Register the HID app again if an earlier attempt was refused. Wear OS only lets a foreground
     * app register, so call this whenever one of our screens comes to the front.
     */
    fun retryRegistration() {
        synchronized(lock) {
            if (listeners.isEmpty() || isAppRegistered) return
            val proxy = hidDeviceProfile.getProxy() ?: return
            Log.i(TAG, "Registering the HID app again")
            hidDeviceApp.registerApp(proxy)
        }
    }

    /**
     * Check if there is any active connection present.
     *
     * @return `true` if HID Host is connected, `false` otherwise.
     */
    fun isConnected(): Boolean = connectedDevice != null

    /**
     * Initiate connection sequence for the specified HID Host. If another device is already
     * connected, it will be disconnected first. If the parameter is `null`, then the service
     * will only disconnect from the current device. Must be called on the main thread.
     *
     * @param device New HID Host to connect to or `null` to disconnect.
     */
    fun requestConnect(device: BluetoothDevice?) {
        synchronized(lock) {
            waitingForDevice = device
            if (!isAppRegistered) {
                // Request will be fulfilled as soon the as app becomes registered.
                return
            }

            connectedDevice = null
            updateDeviceList()

            if (device != null && device == connectedDevice) {
                for (listener in listeners) {
                    listener.onConnectionStateChanged(device, BluetoothProfile.STATE_CONNECTED)
                }
            }
        }
    }

    // Called on a worker thread.
    override fun sendMouse(
        left: Boolean, right: Boolean, middle: Boolean, dX: Int, dY: Int, dWheel: Int
    ) {
        synchronized(lock) {
            if (connectedDevice != null) {
                hidDeviceApp.sendMouse(left, right, middle, dX, dY, dWheel)
            }
        }
    }

    // Called on a worker thread.
    override fun sendKeyboard(
        modifier: Int, key1: Int, key2: Int, key3: Int, key4: Int, key5: Int, key6: Int
    ) {
        synchronized(lock) {
            if (connectedDevice != null) {
                hidDeviceApp.sendKeyboard(modifier, key1, key2, key3, key4, key5, key6)
            }
        }
    }

    // Called on a worker thread.
    fun sendConsumer(usage: Int) {
        synchronized(lock) {
            if (connectedDevice != null) {
                hidDeviceApp.sendConsumer(usage)
            }
        }
    }

    // All callbacks arrive on the main thread.
    private val profileListener: ProfileListener =
        object : ProfileListener {
            override fun onServiceStateChanged(proxy: BluetoothProfile?) {
                synchronized(lock) {
                    if (proxy == null) {
                        if (isAppRegistered) {
                            // Service has disconnected before we could unregister the app.
                            // Notify listeners, update the UI and internal state.
                            onAppStatusChanged(false)
                        }
                    } else {
                        hidDeviceApp.registerApp(proxy)
                    }
                    updateDeviceList()
                    for (listener in listeners) {
                        listener.onServiceStateChanged(proxy)
                    }
                }
            }

            override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
                synchronized(lock) {
                    if (state == BluetoothProfile.STATE_CONNECTED) {
                        // A new connection was established. If we weren't expecting that, it
                        // must be an incoming one. In that case, we shouldn't try to disconnect
                        // from it.
                        waitingForDevice = device
                    } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                        // If we are disconnected from a device we are waiting to connect to, we
                        // ran into a timeout and should no longer try to connect.
                        if (device === waitingForDevice) {
                            waitingForDevice = null
                        }
                    }
                    updateDeviceList()
                    for (listener in listeners) {
                        listener.onConnectionStateChanged(device, state)
                    }
                }
            }

            override fun onAppStatusChanged(registered: Boolean) {
                synchronized(lock) {
                    if (isAppRegistered == registered) {
                        // We are already in the correct state.
                        return
                    }
                    isAppRegistered = registered

                    for (listener in listeners) {
                        listener.onAppStatusChanged(registered)
                    }
                    val waiting = waitingForDevice
                    if (registered && waiting != null) {
                        // Fulfill the postponed request to connect.
                        requestConnect(waiting)
                    }
                }
            }
        }

    // Main thread only.
    private fun updateDeviceList() {
        synchronized(lock) {
            var connected: BluetoothDevice? = null

            // If we are connected to some device, but want to connect to another (or disconnect
            // completely), then we should disconnect all other devices first.
            for (device in hidDeviceProfile.getConnectedDevices()) {
                if (device == waitingForDevice || device == connectedDevice) {
                    connected = device
                } else {
                    hidDeviceProfile.disconnect(device)
                }
            }

            // If there is nothing going on, and we want to connect, then do it.
            val waiting = waitingForDevice
            if (waiting != null &&
                hidDeviceProfile
                    .getDevicesMatchingConnectionStates(
                        intArrayOf(
                            BluetoothProfile.STATE_CONNECTED,
                            BluetoothProfile.STATE_CONNECTING,
                            BluetoothProfile.STATE_DISCONNECTING,
                        ))
                    .isEmpty()
            ) {
                hidDeviceProfile.connect(waiting)
            }

            if (connectedDevice == null && connected != null) {
                connectedDevice = connected
                waitingForDevice = null
            } else if (connectedDevice != null && connected == null) {
                connectedDevice = null
            }
            hidDeviceApp.setDevice(connectedDevice)
        }
    }

    // Main thread only.
    private fun onBatteryChanged(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level >= 0 && scale > 0) {
            val batteryLevel = level.toFloat() / scale.toFloat()
            hidDeviceApp.sendBatteryLevel(batteryLevel)
        } else {
            Log.e(TAG, "Bad battery level data received: level=$level, scale=$scale")
        }
    }

    companion object {
        private const val TAG = "HidDataSender"

        /**
         * Retrieve the singleton instance of the class.
         *
         * @return Singleton instance.
         */
        @JvmStatic
        fun getInstance(): HidDataSender = InstanceHolder.INSTANCE
    }
}
