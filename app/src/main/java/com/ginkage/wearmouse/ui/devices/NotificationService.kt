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

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Intent
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
import android.os.IBinder
import com.ginkage.wearmouse.R
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.ui.round.RoundMouseActivity

/**
 * Shows an ongoing notification while a device is connected. Since Android P a HID Device app only
 * stays registered while it is "visible", i.e. has a running activity or a foreground service; the
 * notification keeps us visible so an active connection isn't dropped.
 */
class NotificationService : Service() {
    private var isForeground = false
    private var notificationManager: NotificationManager? = null
    private val hidDataSender: HidDataSender = HidDataSender.getInstance()

    private val profileListener = object : HidDataSender.ProfileListener {
        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            if (state == BluetoothProfile.STATE_DISCONNECTED) {
                stopSelf()
            }
        }

        override fun onAppStatusChanged(registered: Boolean) {}

        override fun onServiceStateChanged(proxy: BluetoothProfile?) {}
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent != null && intent.action == ACTION_START) {
            val device = intent.getStringExtra(EXTRA_DEVICE)
            val state = intent.getIntExtra(EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)
            updateNotification(device, state)
        }
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        hidDataSender.register(this, profileListener)

        notificationManager = getSystemService(NotificationManager::class.java)?.also {
            it.createNotificationChannel(
                NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    NOTIFICATION_CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_LOW))
        }
    }

    override fun onDestroy() {
        if (isForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isForeground = false
        }
        hidDataSender.unregister(this, profileListener)
        super.onDestroy()
    }

    private fun updateNotification(device: String?, state: Int) {
        var text = getStateName(state)
        if (!device.isNullOrEmpty()) {
            text += ": $device"
        }

        val notification = buildNotification(text)
        if (isForeground) {
            notificationManager?.notify(ONGOING_NOTIFICATION_ID, notification)
        } else {
            startForeground(
                ONGOING_NOTIFICATION_ID, notification, FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            isForeground = true
        }
    }

    private fun buildNotification(text: String): Notification {
        val intent = Intent(this, RoundMouseActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
        val pendingIntent =
            PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        return Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setLocalOnly(true)
            .setOngoing(true)
            .setSmallIcon(applicationInfo.icon)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun getStateName(state: Int): String = getString(
        when (state) {
            BluetoothProfile.STATE_CONNECTED -> R.string.pref_bluetooth_connected
            BluetoothProfile.STATE_CONNECTING -> R.string.pref_bluetooth_connecting
            BluetoothProfile.STATE_DISCONNECTING -> R.string.pref_bluetooth_disconnecting
            BluetoothProfile.STATE_DISCONNECTED -> R.string.pref_bluetooth_disconnected
            else -> R.string.pref_bluetooth_unavailable
        })

    companion object {
        private const val ONGOING_NOTIFICATION_ID = 0x1111
        private const val NOTIFICATION_CHANNEL_ID = "WearMouseNotif"
        private const val NOTIFICATION_CHANNEL_NAME = "All notifications"
        private const val ACTION_START = "com.ginkage.wearmouse.START_NOTIF"
        private const val EXTRA_DEVICE = "EXTRA_DEVICE"
        private const val EXTRA_STATE = "EXTRA_STATE"

        /**
         * Returns an intent for startService() that creates or updates the ongoing notification.
         *
         * @param device Name of the connected device, if any
         * @param state Device connection state
         */
        @JvmStatic
        fun buildIntent(device: String?, state: Int): Intent =
            Intent(ACTION_START).putExtra(EXTRA_DEVICE, device).putExtra(EXTRA_STATE, state)
    }
}
