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

import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar

/** Toolbar screen (Settings, Gallery) that keeps its heading and content clear of the system bars. */
fun AppCompatActivity.setUpToolbarScreen(title: CharSequence) {
    setContentView(R.layout.activity_with_toolbar)
    setSupportActionBar(findViewById<MaterialToolbar>(R.id.toolbar))
    supportActionBar?.title = title
    supportActionBar?.setDisplayHomeAsUpEnabled(true)
    padForSystemBars(findViewById(R.id.root), consume = true)
}
