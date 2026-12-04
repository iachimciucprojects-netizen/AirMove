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

package com.ginkage.wearmouse.ui.devices

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.util.Log
import java.lang.reflect.Method

/** Exposes some hidden methods from the Android framework. */
internal object BluetoothUtils {
    private const val TAG = "BluetoothUtils"
    private val methodCancelBondProcess = lookup("cancelBondProcess") {
        BluetoothDevice::class.java.getMethod("cancelBondProcess")
    }
    private val methodRemoveBond = lookup("removeBond") {
        BluetoothDevice::class.java.getMethod("removeBond")
    }
    private val methodSetScanMode = lookup("setScanMode") {
        BluetoothAdapter::class.java.getMethod(
            "setScanMode", Int::class.java, Int::class.java)
    }

    /** Cancel an in-progress bonding request started with createBond. */
    fun cancelBondProcess(device: BluetoothDevice): Boolean =
        call(methodCancelBondProcess, "cancelBondProcess", device)

    /**
     * Remove bond (pairing) with the remote device.
     *
     * Deletes the link key associated with the remote device, and immediately terminates
     * connections to that device that require authentication and encryption.
     */
    fun removeBond(device: BluetoothDevice): Boolean =
        call(methodRemoveBond, "removeBond", device)

    /**
     * Set the Bluetooth scan mode of the local Bluetooth adapter, which determines if it is
     * connectable and/or discoverable from remote Bluetooth devices.
     *
     * For privacy reasons, discoverable mode is automatically turned off after [duration] seconds.
     */
    fun setScanMode(adapter: BluetoothAdapter, mode: Int, duration: Int): Boolean =
        call(methodSetScanMode, "setScanMode", adapter, mode, duration)

    private fun call(method: Method?, name: String, target: Any, vararg args: Any): Boolean {
        if (method == null) return false
        return try {
            method.invoke(target, *args) as? Boolean ?: false
        } catch (e: Exception) {
            Log.e(TAG, "Error invoking $name", e)
            false
        }
    }

    private inline fun lookup(name: String, find: () -> Method): Method? =
        try {
            find()
        } catch (e: Exception) {
            Log.e(TAG, "Error looking up $name", e)
            null
        }
}
