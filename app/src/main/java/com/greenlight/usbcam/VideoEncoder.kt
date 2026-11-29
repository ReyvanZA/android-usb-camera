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

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.util.Log
import com.serenegiant.usb.Size

/** What the phone's H.264 encoder (the one the recorder uses) can handle. */
object VideoEncoder {
    private val capabilities: MediaCodecInfo.VideoCapabilities? by lazy {
        try {
            // The recorder asks Android for the default encoder, which is the first one listed
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .firstOrNull { it.isEncoder && it.supportedTypes.any { t -> t.equals(MediaFormat.MIMETYPE_VIDEO_AVC, true) } }
                ?.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)?.videoCapabilities
        } catch (t: Throwable) {
            Log.w(TAG, "couldn't read encoder capabilities", t); null
        }
    }

    val available get() = capabilities != null

    /** Unknown capabilities are treated as "try it" rather than blocking the user. */
    fun supports(w: Int, h: Int) = capabilities?.isSizeSupported(w, h) ?: true

    /** About 0.15 bits per pixel per frame, kept within what the encoder accepts. */
    fun autoBitrate(size: Size): Int {
        val target = (size.width.toLong() * size.height * size.fps.coerceIn(5, 60) * 0.15).toLong()
            .coerceIn(2_000_000L, 80_000_000L).toInt()
        return capabilities?.bitrateRange?.clamp(target) ?: target
    }
}
