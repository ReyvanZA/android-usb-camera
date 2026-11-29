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

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val TAG = "UsbCam"

/** Runs [block], logging instead of crashing. Camera controls can fail on odd hardware. */
inline fun safe(what: String, block: () -> Unit) {
    try { block() } catch (t: Throwable) { Log.w(TAG, "$what failed", t) }
}

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

/** Pads [view] so its content stays clear of the status bar, navigation bar and notch. */
fun padForSystemBars(view: View, extra: Int = 0, consume: Boolean = false) {
    ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        v.updatePadding(bars.left + extra, bars.top + extra, bars.right + extra, bars.bottom + extra)
        if (consume) WindowInsetsCompat.CONSUMED else insets
    }
    ViewCompat.requestApplyInsets(view)
}

/** A short, plain-language reason for a failure, for showing to the user. */
fun userMessage(t: Throwable): String {
    val text = generateSequence(t) { it.cause }.mapNotNull { it.message }.joinToString(" ")
    return when {
        text.contains("ENOSPC", true) || text.contains("No space", true) -> "the phone's storage is full"
        t is SecurityException -> "the app isn't allowed to save files (check its permissions)"
        t is IOException -> "the file couldn't be written"
        else -> t.message?.takeIf { it.isNotBlank() } ?: "an unexpected error (${t.javaClass.simpleName})"
    }
}

/** Where and how a new photo or video is saved: Pictures/USB Cam or Movies/USB Cam. */
object MediaFiles {
    const val PHOTO_DIR = "Pictures/USB Cam"
    const val VIDEO_DIR = "Movies/USB Cam"

    fun photoValues() = values("jpg", "image/jpeg", PHOTO_DIR)
    fun videoValues(suffix: String = "") = values("mp4", "video/mp4", VIDEO_DIR, suffix)

    private fun values(ext: String, mime: String, dir: String, suffix: String = "") = ContentValues().apply {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        put(MediaStore.MediaColumns.DISPLAY_NAME, "USBCam_$stamp$suffix.$ext")
        put(MediaStore.MediaColumns.MIME_TYPE, mime)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) put(MediaStore.MediaColumns.RELATIVE_PATH, dir)
    }
}
