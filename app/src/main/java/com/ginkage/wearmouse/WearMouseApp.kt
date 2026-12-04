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

package com.ginkage.wearmouse

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.ginkage.wearmouse.bluetooth.HidDataSender
import com.ginkage.wearmouse.input.SettingsUtil

class WearMouseApp : Application() {

    private lateinit var hidDataSender: HidDataSender
    private lateinit var settingsUtil: SettingsUtil

    // Number of activities between onStart and onStop; 0 means the whole app is in background.
    private var startedActivities = 0

    private val activityLifecycleCallbacks =
        object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedActivities++
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivities = maxOf(0, startedActivities - 1)
                // A configuration change stops and immediately recreates the activity; it is not
                // a move to background (ProcessLifecycleOwner used a delay for the same reason).
                if (startedActivities == 0 && !activity.isChangingConfigurations) {
                    onMoveToBackground()
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

            override fun onActivityResumed(activity: Activity) {
                // Wear OS refuses to register the HID app while we are not on screen (for
                // example when the process starts with the display off), so retry here.
                hidDataSender.retryRegistration()
            }

            override fun onActivityPaused(activity: Activity) {}

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

            override fun onActivityDestroyed(activity: Activity) {}
        }

    override fun onCreate() {
        super.onCreate()
        hidDataSender = HidDataSender.getInstance()
        settingsUtil = SettingsUtil(this)
        registerActivityLifecycleCallbacks(activityLifecycleCallbacks)
    }

    private fun onMoveToBackground() {
        if (!settingsUtil.getBoolean(SettingsUtil.SettingKey.STAY_CONNECTED)) {
            hidDataSender.requestConnect(null)
        }
    }
}
