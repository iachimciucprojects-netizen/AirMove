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

package com.ginkage.wearmouse.sensors

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder

/**
 * Helper class to manage the Sensor Service binding to an Activity.
 *
 * @param context Activity that the service is bound to.
 * @param listener Callback to receive the service instance.
 */
class SensorServiceConnection(
    private val context: Context,
    private val listener: ConnectionListener,
) {

    /** Interface for listening to the service binding event. */
    fun interface ConnectionListener {
        /**
         * Callback that receives the service instance.
         *
         * @param service Service instance.
         */
        fun onServiceConnected(service: SensorService)
    }

    private val connection =
        object : ServiceConnection {
            override fun onServiceConnected(className: ComponentName, service: IBinder?) {
                if (service != null) {
                    val binder = service as SensorService.LocalBinder
                    val instance = binder.getService()
                    this@SensorServiceConnection.service = instance
                    listener.onServiceConnected(instance)
                }
            }

            override fun onServiceDisconnected(className: ComponentName) {
                service = null
            }
        }

    private var service: SensorService? = null
    private var bound = false

    /**
     * Gets the service object instance.
     *
     * @return Service instance.
     */
    fun getService(): SensorService? = service

    /** Connects the activity to the service, starting it if required. */
    fun bind() {
        if (!bound) {
            val intent = Intent(context, SensorService::class.java)
            context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            bound = true
        }
    }

    /** Unbinds the service from the activity. */
    fun unbind() {
        service?.let {
            it.stopInput()
            service = null
        }
        if (bound) {
            context.unbindService(connection)
            bound = false
        }
    }
}
