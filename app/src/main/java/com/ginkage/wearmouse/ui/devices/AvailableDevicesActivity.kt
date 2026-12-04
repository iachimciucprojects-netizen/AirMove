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

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.PowerManager
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.bluetooth.HidDeviceProfile

/**
 * Bluetooth discovery scan for available devices.
 *
 * A scan starts automatically when the screen opens and can be restarted with the scan row once
 * the limited discovery time is over. Tapping a found device starts bonding with it; once bonded it
 * disappears from this list and shows up in the paired list of [WelcomeActivity].
 */
@SuppressLint("MissingPermission")
class AvailableDevicesActivity : Activity() {
    private lateinit var ui: RoundColumn
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private lateinit var hidDeviceProfile: HidDeviceProfile
    private lateinit var wakeLock: PowerManager.WakeLock
    private val hidDataSender: HidDataSender = HidDataSender.getInstance()

    private val availableDevices = LinkedHashMap<String, BluetoothDevice>()
    private var scanTitle = R.string.pref_bluetoothScan
    private var scanEnabled = true

    private var initialized = false
    private var stateReceiverRegistered = false
    private var scanReceiver: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = RoundColumn(this)
        setContentView(ui.scroll)

        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null) {
            finish()
            return
        }
        bluetoothAdapter = adapter
        hidDeviceProfile = hidDataSender.register(this, profileListener)

        scanEnabled = !bluetoothAdapter.isDiscovering

        registerReceiver(
            bluetoothStateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        stateReceiverRegistered = true

        if (checkSelfPermission(ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(ACCESS_FINE_LOCATION), PERMISSION_REQUEST)
        }

        @Suppress("DEPRECATION")
        val flags = PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(flags, "WearMouse:PokeScreen")
        // Not reference counted: onStart may acquire repeatedly and the timeout may expire first.
        wakeLock.setReferenceCounted(false)

        initialized = true
        render()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST &&
            (grantResults.isEmpty() || grantResults[0] != PackageManager.PERMISSION_GRANTED)) {
            finish()
        }
    }

    override fun onStart() {
        super.onStart()
        if (!initialized) return
        checkBluetoothState()
        wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS)
    }

    override fun onResume() {
        super.onResume()
        ui.scroll.requestFocus()
    }

    override fun onDestroy() {
        if (initialized) {
            if (wakeLock.isHeld) {
                wakeLock.release()
            }
            stopDiscovery()
            unregisterScanReceiver()
            if (stateReceiverRegistered) {
                unregisterReceiver(bluetoothStateReceiver)
                stateReceiverRegistered = false
            }
            hidDataSender.unregister(this, profileListener)
        }
        super.onDestroy()
    }

    private fun render() {
        ui.clear()
        ui.title(getString(R.string.pref_bluetoothAvailable))
        ui.row("🔍  " + getString(scanTitle), enabled = scanEnabled) {
            availableDevices.clear()
            startDiscovery()
            render()
        }
        for (device in availableDevices.values) {
            val summary = when (device.bondState) {
                BluetoothDevice.BOND_BONDING -> getString(R.string.pref_bluetooth_pairing)
                BluetoothDevice.BOND_NONE -> getString(R.string.pref_bluetooth_available)
                else -> null
            }
            ui.row(
                device.icon() + "  " + device.displayName(),
                summary,
                enabled = device.bondState == BluetoothDevice.BOND_NONE,
            ) {
                // Discovery may be in progress, so cancel it before attempting to bond.
                stopDiscovery()
                device.createBond()
                render()
            }
        }
    }

    private fun addAvailableDevice(device: BluetoothDevice) {
        if (device.bondState == BluetoothDevice.BOND_NONE) {
            availableDevices[device.address] = device
        }
    }

    private fun updateAvailableDevice(device: BluetoothDevice) {
        if (device.address !in availableDevices) return
        when (device.bondState) {
            BluetoothDevice.BOND_BONDED -> availableDevices.remove(device.address)
            // The stored instance may be stale, keep the fresh one for the bond state.
            else -> availableDevices[device.address] = device
        }
    }

    private fun checkBluetoothState() {
        when (bluetoothAdapter.state) {
            BluetoothAdapter.STATE_OFF -> {
                scanTitle = R.string.generic_disabled
                scanEnabled = false
                availableDevices.clear()
            }
            BluetoothAdapter.STATE_TURNING_ON, BluetoothAdapter.STATE_TURNING_OFF -> {
                scanEnabled = false
                availableDevices.clear()
                startActivity(Intent(this, BluetoothStateActivity::class.java))
            }
            BluetoothAdapter.STATE_ON -> {
                scanTitle = R.string.pref_bluetoothScan
                scanEnabled = true
                registerScanReceiver()
                startDiscovery()
            }
        }
        render()
    }

    private fun startDiscovery() {
        if (bluetoothAdapter.isDiscovering) {
            bluetoothAdapter.cancelDiscovery()
        }
        bluetoothAdapter.startDiscovery()
        scanEnabled = false
    }

    private fun stopDiscovery() {
        if (bluetoothAdapter.isDiscovering) {
            bluetoothAdapter.cancelDiscovery()
        }
    }

    private fun registerScanReceiver() {
        if (scanReceiver != null) return

        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_NAME_CHANGED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        val receiver = BluetoothScanReceiver()
        registerReceiver(receiver, filter)
        scanReceiver = receiver

        if (!BluetoothUtils.setScanMode(
                bluetoothAdapter, BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE, 0)) {
            startActivityForResult(
                Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE), DISCOVERABLE_REQUEST)
        }
    }

    private fun unregisterScanReceiver() {
        val receiver = scanReceiver ?: return
        unregisterReceiver(receiver)
        scanReceiver = null
        BluetoothUtils.setScanMode(bluetoothAdapter, BluetoothAdapter.SCAN_MODE_CONNECTABLE, 0)
    }

    private inner class BluetoothScanReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = intent.bluetoothDevice()
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND ->
                    if (device != null && hidDeviceProfile.isProfileSupported(device)) {
                        addAvailableDevice(device)
                    }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    scanEnabled = false
                    scanTitle = R.string.pref_bluetoothScan_scanning
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    scanEnabled = true
                    scanTitle = R.string.pref_bluetoothScan
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> device?.let { updateAvailableDevice(it) }
                BluetoothDevice.ACTION_NAME_CHANGED -> Unit
                else -> return
            }
            render()
        }
    }

    private val bluetoothStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (BluetoothAdapter.ACTION_STATE_CHANGED == intent.action) {
                checkBluetoothState()
            }
        }
    }

    private val profileListener = object : HidDataSender.ProfileListener {
        override fun onServiceStateChanged(proxy: BluetoothProfile?) {}

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {}

        override fun onAppStatusChanged(registered: Boolean) {
            if (!registered) {
                finish()
            }
        }
    }

    private companion object {
        const val PERMISSION_REQUEST = 1
        const val DISCOVERABLE_REQUEST = 2
        const val WAKE_LOCK_TIMEOUT_MS = 3 * 60 * 1000L
    }
}
