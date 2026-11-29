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

import android.content.ContentResolver
import android.content.ContentValues
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import java.nio.ByteBuffer

/**
 * Rotation is stored as metadata, the same way phone cameras do it, so files keep full resolution
 * and open upright (portrait when turned 90/270) in any gallery.
 */
object Rotation {
    fun tagPhoto(resolver: ContentResolver, uri: Uri, degrees: Int) {
        if (degrees % 360 == 0) return
        resolver.openFileDescriptor(uri, "rw")!!.use { pfd ->
            val exif = ExifInterface(pfd.fileDescriptor)
            exif.setAttribute(ExifInterface.TAG_ORIENTATION, when (degrees % 360) {
                90 -> ExifInterface.ORIENTATION_ROTATE_90
                180 -> ExifInterface.ORIENTATION_ROTATE_180
                270 -> ExifInterface.ORIENTATION_ROTATE_270
                else -> ExifInterface.ORIENTATION_NORMAL
            }.toString())
            exif.saveAttributes()
        }
    }

    /**
     * Copies the video into a new file with a rotation flag (no re-encoding, no quality loss),
     * then removes the original. Returns false if that failed, in which case the original
     * (unrotated) video is kept so nothing is lost.
     */
    fun tagVideo(resolver: ContentResolver, src: Uri, degrees: Int, values: ContentValues): Boolean {
        if (degrees % 360 == 0) return true
        var dst: Uri? = null
        val extractor = MediaExtractor()
        try {
            dst = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openFileDescriptor(src, "r")!!.use { extractor.setDataSource(it.fileDescriptor) }
            resolver.openFileDescriptor(dst, "rw")!!.use { out ->
                val muxer = MediaMuxer(out.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                try {
                    muxer.setOrientationHint(degrees % 360)
                    val trackMap = HashMap<Int, Int>()
                    var maxSample = 1 shl 20
                    for (i in 0 until extractor.trackCount) {
                        val format = extractor.getTrackFormat(i)
                        extractor.selectTrack(i)
                        trackMap[i] = muxer.addTrack(format)
                        if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE))
                            maxSample = maxOf(maxSample, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                    }
                    muxer.start()
                    val buf = ByteBuffer.allocate(maxOf(maxSample, 8 shl 20))
                    val info = MediaCodec.BufferInfo()
                    while (true) {
                        info.offset = 0
                        info.size = extractor.readSampleData(buf, 0)
                        if (info.size < 0) break
                        info.presentationTimeUs = extractor.sampleTime
                        info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                        muxer.writeSampleData(trackMap.getValue(extractor.sampleTrackIndex), buf, info)
                        extractor.advance()
                    }
                    muxer.stop()
                } finally {
                    muxer.release()
                }
            }
            resolver.delete(src, null, null)
            return true
        } catch (t: Throwable) {
            Log.e(TAG, "couldn't add rotation to video; keeping it unrotated", t)
            dst?.let { runCatching { resolver.delete(it, null, null) } }
            return false
        } finally {
            extractor.release()
        }
    }
}
