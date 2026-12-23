package com.greenlight.usbcam

import android.content.ContentResolver
import android.content.ContentValues
import android.location.Location
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object MediaTags {
    fun tagPhoto(resolver: ContentResolver, uri: Uri, degrees: Int, takenAt: Date, location: Location?) = edit(resolver, uri) { exif ->
        if (degrees % 360 != 0) exif.setAttribute(ExifInterface.TAG_ORIENTATION, when (degrees % 360) {
            90 -> ExifInterface.ORIENTATION_ROTATE_90
            180 -> ExifInterface.ORIENTATION_ROTATE_180
            270 -> ExifInterface.ORIENTATION_ROTATE_270
            else -> ExifInterface.ORIENTATION_NORMAL
        }.toString())
        val time = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(takenAt)
        val zone = SimpleDateFormat("XXX", Locale.US).format(takenAt).let { if (it == "Z") "+00:00" else it }
        for (tag in TIME_TAGS) exif.setAttribute(tag, time)
        for (tag in ZONE_TAGS) exif.setAttribute(tag, zone)
        location?.let(exif::setGpsInfo)
    }

    fun addLocation(resolver: ContentResolver, uri: Uri, location: Location) {
        val known = resolver.openInputStream(uri)!!.use { ExifInterface(it).latLong != null }
        if (!known) edit(resolver, uri) { it.setGpsInfo(location) }
    }

    private fun edit(resolver: ContentResolver, uri: Uri, change: (ExifInterface) -> Unit) =
        resolver.openFileDescriptor(uri, "rw")!!.use { pfd ->
            val exif = ExifInterface(pfd.fileDescriptor)
            change(exif)
            exif.saveAttributes()
        }

    private val TIME_TAGS = listOf(ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED)
    private val ZONE_TAGS = listOf(ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_DIGITIZED)

    fun tagVideo(resolver: ContentResolver, src: Uri, degrees: Int, location: Location?, values: ContentValues): Boolean {
        if (degrees % 360 == 0 && location == null) return true
        var dst: Uri? = null
        val extractor = MediaExtractor()
        try {
            dst = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openFileDescriptor(src, "r")!!.use { extractor.setDataSource(it.fileDescriptor) }
            resolver.openFileDescriptor(dst, "rw")!!.use { out ->
                val muxer = MediaMuxer(out.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                try {
                    muxer.setOrientationHint(degrees % 360)
                    location?.let { muxer.setLocation(it.latitude.toFloat(), it.longitude.toFloat()) }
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
            Log.e(TAG, "couldn't add rotation or location to the video; keeping it as recorded", t)
            dst?.let { runCatching { resolver.delete(it, null, null) } }
            return false
        } finally {
            extractor.release()
        }
    }
}
