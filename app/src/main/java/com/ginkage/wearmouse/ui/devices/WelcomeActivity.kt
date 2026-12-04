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

import android.Manifest.permission.BLUETOOTH
import android.Manifest.permission.BLUETOOTH_ADVERTISE
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.bluetooth.HidDeviceProfile
import com.ginkage.wearmouse.ui.round.RoundMouseActivity

/**
 * Entry point for device management: asks for the Bluetooth permissions, then lists the paired
 * devices. Tap connects or disconnects a device, long press offers to forget it.
 */
@SuppressLint("MissingPermission")
class WelcomeActivity : Activity() {
    private lateinit var ui: RoundColumn
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private lateinit var hidDeviceProfile: HidDeviceProfile
    private val hidDataSender: HidDataSender = HidDataSender.getInstance()

    private val bondedDevices = LinkedHashMap<String, BluetoothDevice>()
    private var pendingForget: String? = null

    /** True once permissions are granted and the profile listener is registered. */
    private var ready = false
    private var resumed = false
    private var scanReceiverRegistered = false
    private var enableRequested = false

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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val missing = REQUIRED_PERMISSIONS.filter {
                checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
            }
            if (missing.isNotEmpty()) {
                render()
                requestPermissions(missing.toTypedArray(), PERMISSION_REQUEST)
                return
            }
        }

        startDevices()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startDevices()
            } else {
                finish()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (ready) {
            ensureBluetoothEnabled()
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (ready) {
            updateBluetoothStateAndDevices()
        }
        ui.scroll.requestFocus()
    }

    override fun onPause() {
        resumed = false
        unregisterScanReceiver()
        super.onPause()
    }

    override fun onDestroy() {
        // The state receiver may have re-registered it while paused.
        unregisterScanReceiver()
        if (ready) {
            unregisterReceiver(bluetoothStateReceiver)
            hidDataSender.unregister(this, profileListener)
            stopService(Intent(this, NotificationService::class.java))
        }
        super.onDestroy()
    }

    private fun startDevices() {
        if (ready) return
        ready = true
        hidDeviceProfile = hidDataSender.register(this, profileListener)
        registerReceiver(
            bluetoothStateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        ensureBluetoothEnabled()
        // The permission result normally arrives before onResume, which then fills the list.
        if (resumed) {
            updateBluetoothStateAndDevices()
        } else {
            render()
        }
    }

    private fun ensureBluetoothEnabled() {
        if (bluetoothAdapter.isEnabled || enableRequested) return
        // Asked once per screen so that declining the system prompt doesn't loop through onStart.
        enableRequested = true
        try {
            // BluetoothAdapter.enable() is a no-op for apps targeting API 33+.
            startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No activity to enable Bluetooth", e)
            @Suppress("DEPRECATION")
            bluetoothAdapter.enable()
        }
    }

    private fun updateBluetoothStateAndDevices() {
        when (bluetoothAdapter.state) {
            BluetoothAdapter.STATE_OFF -> {
                unregisterScanReceiver()
                bondedDevices.clear()
            }
            BluetoothAdapter.STATE_TURNING_ON, BluetoothAdapter.STATE_TURNING_OFF -> {
                bondedDevices.clear()
                startActivity(Intent(this, BluetoothStateActivity::class.java))
            }
            BluetoothAdapter.STATE_ON -> {
                registerScanReceiver()
                bluetoothAdapter.bondedDevices.orEmpty().forEach { updateBondState(it) }
            }
        }
        render()
    }

    /** Keeps [bondedDevices] in sync with the device's bond state; a bonding device keeps its row. */
    private fun updateBondState(device: BluetoothDevice) {
        when (device.bondState) {
            BluetoothDevice.BOND_BONDED -> bondedDevices[device.address] = device
            BluetoothDevice.BOND_NONE -> {
                bondedDevices.remove(device.address)
                if (pendingForget == device.address) {
                    pendingForget = null
                }
            }
        }
    }

    private fun registerScanReceiver() {
        if (scanReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_NAME_CHANGED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        registerReceiver(bluetoothScanReceiver, filter)
        scanReceiverRegistered = true
        BluetoothUtils.setScanMode(
            bluetoothAdapter, BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE, 0)
    }

    private fun unregisterScanReceiver() {
        if (!scanReceiverRegistered) return
        unregisterReceiver(bluetoothScanReceiver)
        scanReceiverRegistered = false
        BluetoothUtils.setScanMode(bluetoothAdapter, BluetoothAdapter.SCAN_MODE_CONNECTABLE, 0)
    }

    private fun render() {
        ui.clear()
        ui.title(getString(R.string.pref_bluetooth))
        if (!ready) return

        when (bluetoothAdapter.state) {
            BluetoothAdapter.STATE_OFF ->
                ui.caption("Bluetooth: " + getString(R.string.generic_disabled))
            BluetoothAdapter.STATE_TURNING_ON ->
                ui.caption(getString(R.string.pref_bluetooth_turningOn))
            BluetoothAdapter.STATE_TURNING_OFF ->
                ui.caption(getString(R.string.pref_bluetooth_turningOff))
            BluetoothAdapter.STATE_ON ->
                if (bondedDevices.isEmpty()) ui.caption("Нет сопряжённых устройств")
        }

        var anyForgettable = false
        for (device in bondedDevices.values) {
            anyForgettable = deviceRow(device) || anyForgettable
        }

        ui.row("🔍  " + getString(R.string.pref_bluetoothAvailable)) {
            startActivity(Intent(this, AvailableDevicesActivity::class.java))
        }
        ui.row("ℹ  " + getString(R.string.pref_appAbout)) {
            startActivity(Intent(this, AboutActivity::class.java))
        }
        if (anyForgettable) {
            ui.caption("Удерживайте устройство, чтобы удалить его", DeviceColors.DIM)
        }
    }

    /** Adds the row for [device]; returns whether it can be forgotten with a long press. */
    private fun deviceRow(device: BluetoothDevice): Boolean {
        val supported = hidDeviceProfile.isProfileSupported(device)
        val state = hidDeviceProfile.getConnectionState(device)
        val summary = getString(
            if (!supported) {
                R.string.pref_bluetooth_unavailable
            } else {
                when (state) {
                    BluetoothProfile.STATE_CONNECTED -> R.string.pref_bluetooth_connected
                    BluetoothProfile.STATE_CONNECTING -> R.string.pref_bluetooth_connecting
                    BluetoothProfile.STATE_DISCONNECTING -> R.string.pref_bluetooth_disconnecting
                    else -> R.string.pref_bluetooth_disconnected
                }
            })
        val enabled = supported &&
            device.bondState == BluetoothDevice.BOND_BONDED &&
            (state == BluetoothProfile.STATE_CONNECTED ||
                state == BluetoothProfile.STATE_DISCONNECTED)
        // Never offer to unpair the companion phone, nor a host that is in use.
        val canForget = enabled && state != BluetoothProfile.STATE_CONNECTED && !device.isPhone()

        ui.row(
            device.icon() + "  " + device.displayName(),
            summary,
            enabled,
            onLongClick = if (canForget) {
                {
                    pendingForget = device.address
                    render()
                }
            } else {
                null
            },
        ) {
            pendingForget = null
            if (state == BluetoothProfile.STATE_CONNECTED ||
                state == BluetoothProfile.STATE_CONNECTING) {
                hidDataSender.requestConnect(null)
            } else {
                hidDataSender.requestConnect(device)
            }
            render()
        }

        if (canForget && pendingForget == device.address) {
            ui.caption("Удалить «${device.displayName()}»?")
            ui.row("✓  " + getString(R.string.pref_bluetooth_forget)) {
                pendingForget = null
                requestUnpair(device)
                render()
            }
            ui.row("✕  Отмена") {
                pendingForget = null
                render()
            }
        }
        return canForget
    }

    private fun requestUnpair(device: BluetoothDevice) {
        when (device.bondState) {
            BluetoothDevice.BOND_BONDING -> BluetoothUtils.cancelBondProcess(device)
            BluetoothDevice.BOND_NONE -> Unit
            else -> if (!BluetoothUtils.removeBond(device)) {
                Log.w(TAG, "Unpair request rejected straight away.")
            }
        }
    }

    private val profileListener = object : HidDataSender.ProfileListener {
        override fun onServiceStateChanged(proxy: BluetoothProfile?) {
            if (proxy != null) {
                render()
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            updateBondState(device)
            render()

            if (state != BluetoothProfile.STATE_DISCONNECTED) {
                val intent = NotificationService.buildIntent(device.name, state)
                intent.setClass(this@WelcomeActivity, NotificationService::class.java)
                startService(intent)
            }

            if (state == BluetoothProfile.STATE_CONNECTED) {
                startActivity(
                    Intent(this@WelcomeActivity, RoundMouseActivity::class.java)
                        .addFlags(
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                finish()
            }
        }

        override fun onAppStatusChanged(registered: Boolean) {
            if (!registered) {
                finish()
            }
        }
    }

    /** Bond and name changes of remote devices. */
    private val bluetoothScanReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = intent.bluetoothDevice() ?: return
            when (intent.action) {
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    updateBondState(device)
                    render()
                }
                BluetoothDevice.ACTION_NAME_CHANGED -> render()
            }
        }
    }

    private val bluetoothStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (BluetoothAdapter.ACTION_STATE_CHANGED == intent.action) {
                updateBluetoothStateAndDevices()
            }
        }
    }

    private companion object {
        const val TAG = "BluetoothSettings"
        const val PERMISSION_REQUEST = 1
        val REQUIRED_PERMISSIONS =
            listOf(BLUETOOTH_ADVERTISE, BLUETOOTH_CONNECT, BLUETOOTH_SCAN, BLUETOOTH)
    }
}
