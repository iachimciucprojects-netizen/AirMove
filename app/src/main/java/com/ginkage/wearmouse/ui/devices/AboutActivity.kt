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
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.widget.ImageView
import android.widget.LinearLayout
import com.ginkage.wearmouse.R

/** App name, version and the open source license, which unfolds in place. */
class AboutActivity : Activity() {
    private lateinit var ui: RoundColumn
    private var showLicense = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = RoundColumn(this)
        setContentView(ui.scroll)
        render()
    }

    override fun onResume() {
        super.onResume()
        ui.scroll.requestFocus()
    }

    private fun render() {
        ui.clear()
        ui.title(getString(R.string.pref_appAbout))

        val icon = ImageView(this)
        icon.setImageResource(R.drawable.ic_launcher)
        val size = ui.dp(48)
        ui.column.addView(icon, LinearLayout.LayoutParams(size, size))

        ui.column.addView(ui.text(getString(R.string.app_name), 16f, Color.WHITE, bold = true))
        ui.caption("Версия " + versionName())

        ui.row((if (showLicense) "▾  " else "▸  ") + getString(R.string.pref_about_openSource)) {
            showLicense = !showLicense
            render()
        }
        if (showLicense) {
            ui.body(licenseText())
        }
    }

    @Suppress("DEPRECATION")
    private fun versionName(): String =
        try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (e: PackageManager.NameNotFoundException) {
            null
        } ?: "0.01"

    private fun licenseText(): String =
        resources.openRawResource(R.raw.apache_license).bufferedReader(Charsets.UTF_8).use {
            it.readText()
        }
}
