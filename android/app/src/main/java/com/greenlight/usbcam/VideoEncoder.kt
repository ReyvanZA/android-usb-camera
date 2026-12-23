package com.greenlight.usbcam

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.util.Log
import com.serenegiant.usb.Size

object VideoEncoder {
    private val capabilities: MediaCodecInfo.VideoCapabilities? by lazy {
        try {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .firstOrNull { it.isEncoder && it.supportedTypes.any { t -> t.equals(MediaFormat.MIMETYPE_VIDEO_AVC, true) } }
                ?.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)?.videoCapabilities
        } catch (t: Throwable) {
            Log.w(TAG, "couldn't read encoder capabilities", t); null
        }
    }

    val available get() = capabilities != null

    fun supports(w: Int, h: Int) = capabilities?.isSizeSupported(w, h) ?: true

    fun autoBitrate(size: Size): Int {
        val target = (size.width.toLong() * size.height * size.fps.coerceIn(5, 60) * 0.15).toLong()
            .coerceIn(2_000_000L, 80_000_000L).toInt()
        return capabilities?.bitrateRange?.clamp(target) ?: target
    }
}
