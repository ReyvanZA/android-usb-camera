/*
 * USB Cam - Android app for UVC USB cameras
 * Copyright (C) 2026 ReyvanZA
 * Based on USB Cam by ReyvanZA - https://github.com/ReyvanZA/android-usb-camera
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Licensed under the GNU GPL v3 or later, with an additional attribution term
 * (GPL section 7(b)). See the LICENSE and NOTICE files.
 */

package com.greenlight.usbcam

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setUpToolbarScreen(getString(R.string.settings))
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction().replace(R.id.content, SettingsFragment()).commit()
        }
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    class SettingsFragment : PreferenceFragmentCompat() {
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            val prefs = Prefs(requireContext())
            setPreferencesFromResource(R.xml.preferences, rootKey)

            // Resolution and frame rate belong to the camera in use, not the whole app
            listOf("resolution", "fps").forEach { key ->
                findPreference<ListPreference>(key)?.let { p ->
                    p.preferenceDataStore = prefs.cameraModeStore
                    p.value = prefs.cameraModeStore.getString(key, if (key == "fps") "max" else "auto")
                }
            }

            val sizes = prefs.cameraSizes()
            findPreference<ListPreference>("resolution")?.apply {
                entries = (listOf("Highest available (native)") + sizes.map(Prefs::sizeLabel)).toTypedArray()
                entryValues = (listOf("auto") + sizes.map(Prefs::sizeKey)).toTypedArray()
                if (value !in entryValues) value = "auto"
                if (sizes.isEmpty()) {
                    summaryProvider = null // can't combine the automatic summary with a custom one
                    summary = "Plug in a camera first to see its resolutions"
                }
            }
            prefs.cameraName.takeIf { it.isNotBlank() }?.let { name ->
                findPreference<PreferenceCategory>("camera_cat")?.title = "Camera: $name (remembered for this camera)"
            }

            val ctx = requireContext()
            val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull()
            findPreference<Preference>("about")?.summary = "Version ${version ?: "?"}"
            findPreference<Preference>("camera_report")?.summary = prefs.cameraReport.ifBlank { "No camera connected yet" }
        }
    }
}
