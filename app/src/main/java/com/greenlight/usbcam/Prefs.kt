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

import android.content.Context
import android.content.SharedPreferences
import android.hardware.usb.UsbDevice
import androidx.core.content.edit
import androidx.preference.PreferenceDataStore
import androidx.preference.PreferenceManager
import com.serenegiant.usb.Size
import com.serenegiant.usb.UVCCamera

/**
 * Typed access to everything the app remembers.
 *
 * App-wide settings use plain keys (the same keys as res/xml/preferences.xml).
 * Per-camera values (video mode, the camera's list of modes, its name) are keyed by the camera's
 * USB vendor:product id, so each camera gets its own set back when it is plugged in again.
 * Camera image adjustments are stored by [CameraControls] the same way.
 */
class Prefs(context: Context) {
    val sp: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)

    // ---- app-wide settings (edited on the Settings screen)
    val keepScreenOn get() = sp.getBoolean("keep_screen_on", true)
    val showInfo get() = sp.getBoolean("show_info", true)
    val jpegQuality get() = sp.getInt("jpeg_quality", 95).coerceIn(50, 100)
    val recordAudio get() = sp.getBoolean("record_audio", false)
    val audioSampleRate get() = sp.getString("audio_sample_rate", "48000")!!.toIntOrNull() ?: 48000
    val audioChannels get() = sp.getString("audio_channels", "1")!!.toIntOrNull() ?: 1
    val mirror get() = sp.getBoolean("mirror", false)
    val burstShots get() = (sp.getString("burst", "3")!!.toIntOrNull() ?: 1).coerceIn(1, 5)
    val sharpenAmount get() = sp.getString("sharpen", "0")!!.toFloatOrNull() ?: 0f
    /** null = automatic */
    val videoBitrateMbps: Int? get() = sp.getString("video_bitrate", "auto")!!.toIntOrNull()

    // ---- view state (main screen buttons)
    var fillScreen: Boolean
        get() = sp.getBoolean("fill_screen", true)
        set(v) = sp.edit { putBoolean("fill_screen", v) }
    var rotation: Int
        get() = sp.getInt("rotation", 0)
        set(v) = sp.edit { putInt("rotation", v) }
    val zoom get() = sp.getFloat("zoom", 1f)
    val panX get() = sp.getFloat("pan_x", 0f)
    val panY get() = sp.getFloat("pan_y", 0f)
    fun saveView(zoom: Float, panX: Float, panY: Float) =
        sp.edit { putFloat("zoom", zoom).putFloat("pan_x", panX).putFloat("pan_y", panY) }

    // ---- per camera
    /** The camera in use (or last used), as [deviceId]. */
    var activeCamera: String
        get() = sp.getString("active_camera", "")!!
        set(v) = sp.edit { putString("active_camera", v) }

    /** "auto" (largest) or a [sizeKey]. */
    var resolution: String
        get() = sp.getString(resolutionKey, "auto")!!
        set(v) = sp.edit { putString(resolutionKey, v) }

    /** null = highest the mode allows. */
    var fps: Int?
        get() = sp.getString(fpsKey, "max")!!.toIntOrNull()
        set(v) = sp.edit { putString(fpsKey, v?.toString() ?: "max") }

    val cameraName get() = sp.getString("name_$activeCamera", "")!!

    var cameraReport: String
        get() = sp.getString("camera_report", "")!!
        set(v) = sp.edit { putString("camera_report", v) }

    /** The active camera's modes, largest first; empty until the camera has been opened once. */
    fun cameraSizes(): List<Size> =
        sp.getString("sizes_$activeCamera", "")!!.lines().mapNotNull(::parseSize)

    fun rememberCamera(device: UsbDevice, sizes: List<Size>) {
        val unique = sizes.distinctBy(::sizeKey).sortedWith(LARGEST_FIRST)
        val native = unique.firstOrNull()
        val name = device.productName ?: "USB camera"
        sp.edit {
            putString("sizes_${deviceId(device)}", unique.joinToString("\n") { "${sizeKey(it)}|${fpsOf(it).joinToString(",")}" })
            putString("name_${deviceId(device)}", name)
            putString("camera_report", buildString {
                append(name)
                device.manufacturerName?.let { append(" by $it") }
                append(" (${deviceId(device)})")
                if (native != null) append(", max ${native.width}×${native.height}, ${unique.size} modes")
            })
        }
    }

    /** Lets the Settings screen edit the active camera's resolution and frame rate directly. */
    val cameraModeStore = object : PreferenceDataStore() {
        override fun getString(key: String, defValue: String?) = when (key) {
            "resolution" -> sp.getString(resolutionKey, defValue)
            "fps" -> sp.getString(fpsKey, defValue)
            else -> sp.getString(key, defValue)
        }
        override fun putString(key: String, value: String?) = sp.edit {
            putString(when (key) { "resolution" -> resolutionKey; "fps" -> fpsKey; else -> key }, value)
        }
    }

    private val resolutionKey get() = "res_$activeCamera"
    private val fpsKey get() = "fps_$activeCamera"

    companion object {
        /** Largest picture first; MJPEG before YUV at the same size because it allows higher frame rates. */
        val LARGEST_FIRST: Comparator<Size> = compareByDescending<Size> { it.width.toLong() * it.height }
            .thenByDescending { it.type == UVCCamera.UVC_VS_FRAME_MJPEG }
            .thenByDescending { fpsOf(it).max() }

        fun deviceId(d: UsbDevice) = "%04x:%04x".format(d.vendorId, d.productId)
        fun sizeKey(s: Size) = "${s.width}x${s.height}:${s.type}"
        fun fpsOf(s: Size): List<Int> = s.fpsList.orEmpty().ifEmpty { listOf(s.fps) }
        fun formatName(type: Int) = when (type) {
            UVCCamera.UVC_VS_FRAME_MJPEG -> "MJPEG"
            UVCCamera.UVC_VS_FRAME_UNCOMPRESSED -> "YUV"
            else -> "type $type"
        }
        fun sizeLabel(s: Size) = "${s.width} × ${s.height}  ·  ${formatName(s.type)}  ·  up to ${fpsOf(s).max()} fps"

        /** Parses "WxH:type|fps,fps,..." */
        private fun parseSize(line: String): Size? {
            val parts = line.split("|")
            val type = parts[0].substringAfter(":", "").toIntOrNull() ?: return null
            val wh = parts[0].substringBefore(":").split("x").mapNotNull { it.toIntOrNull() }
            if (wh.size != 2) return null
            val rates = parts.getOrNull(1)?.split(",")?.mapNotNull { it.toIntOrNull() }.orEmpty().ifEmpty { listOf(30) }
            return Size(type, wh[0], wh[1], rates.max(), rates)
        }
    }
}
