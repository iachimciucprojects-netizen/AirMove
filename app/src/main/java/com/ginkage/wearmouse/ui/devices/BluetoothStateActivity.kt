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

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.ginkage.wearmouse.R

/** Shows a spinner while Bluetooth is turning on or off, and closes itself once it settles. */
class BluetoothStateActivity : Activity() {
    private lateinit var stateText: TextView

    private val bluetoothStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (BluetoothAdapter.ACTION_STATE_CHANGED == intent.action) {
                checkState(intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = RoundColumn(this)
        val pad = resources.displayMetrics.widthPixels / 8

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER
        root.setPadding(pad, pad, pad, pad)
        root.setBackgroundColor(DeviceColors.BG)

        stateText = ui.text(getString(R.string.pref_bluetooth_turningOn), 16f, Color.WHITE, bold = true)
        root.addView(stateText)

        val spinner = ProgressBar(this)
        spinner.isIndeterminate = true
        spinner.indeterminateTintList = ColorStateList.valueOf(DeviceColors.PURPLE_LIGHT)
        val lp = LinearLayout.LayoutParams(ui.dp(40), ui.dp(40))
        lp.topMargin = ui.dp(12)
        lp.bottomMargin = ui.dp(12)
        root.addView(spinner, lp)

        root.addView(ui.text(getString(R.string.please_wait), 14f, DeviceColors.PURPLE_LIGHT, bold = false))
        setContentView(root)

        registerReceiver(
            bluetoothStateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        checkState(
            getSystemService(BluetoothManager::class.java)?.adapter?.state
                ?: BluetoothAdapter.STATE_OFF)
    }

    override fun onDestroy() {
        unregisterReceiver(bluetoothStateReceiver)
        super.onDestroy()
    }

    private fun checkState(state: Int) {
        when (state) {
            BluetoothAdapter.STATE_TURNING_ON ->
                stateText.setText(R.string.pref_bluetooth_turningOn)
            BluetoothAdapter.STATE_TURNING_OFF ->
                stateText.setText(R.string.pref_bluetooth_turningOff)
            else -> finish()
        }
    }
}
