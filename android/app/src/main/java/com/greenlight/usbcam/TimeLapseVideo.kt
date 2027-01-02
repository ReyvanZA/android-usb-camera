package com.greenlight.usbcam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.provider.MediaStore
import java.io.File
import java.io.IOException

class TimeLapseVideo(private val context: Context, private val fps: Int = 30) {
    @Volatile var failed = false

    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var file: File? = null
    private var width = 0
    private var height = 0
    private var track = -1
    private var queued = 0
    private var written = 0
    private var closed = false
    private val info = MediaCodec.BufferInfo()

    fun add(jpeg: ByteArray, rotation: Int) {
        if (closed) return
        val picture = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return
        val upright = if (rotation % 360 == 0) picture
            else Bitmap.createBitmap(picture, 0, 0, picture.width, picture.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
        if (codec == null) start(upright.width, upright.height)
        val frame = if (upright.width == width && upright.height == height) upright
            else Bitmap.createScaledBitmap(upright, width, height, true)
        val encoder = codec ?: return
        val index = awaitInput(encoder)
        fill(encoder.getInputImage(index) ?: throw IOException("the video encoder gave no input image"), frame)
        encoder.queueInputBuffer(index, 0, width * height * 3 / 2, queued * 1_000_000L / fps, 0)
        queued++
        drain(false)
        for (b in listOf(frame, upright, picture).distinct()) b.recycle()
    }

    fun finish(): Boolean {
        if (closed) return false
        closed = true
        val temp = file
        try {
            val encoder = codec ?: return false
            encoder.queueInputBuffer(awaitInput(encoder), 0, 0, queued * 1_000_000L / fps, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            drain(true)
            if (written == 0) return false
            muxer?.stop()
            publish(temp ?: return false)
            return true
        } finally {
            safe("release encoder") { codec?.stop(); codec?.release() }
            safe("release muxer") { muxer?.release() }
            temp?.delete()
        }
    }

    private fun start(w: Int, h: Int) {
        var scale = 1f
        fun even(v: Int) = (v * scale).toInt() / 2 * 2
        for (longSide in listOf(3840, 1920, 1280, 640)) {
            if (VideoEncoder.supports(even(w), even(h))) break
            scale = minOf(1f, longSide.toFloat() / maxOf(w, h))
        }
        width = even(w)
        height = even(h)
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, (width.toLong() * height * fps * 0.15).toLong().coerceIn(2_000_000L, 40_000_000L).toInt())
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec = encoder
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()
        val temp = File.createTempFile("timelapse", ".mp4", context.cacheDir)
        file = temp
        muxer = MediaMuxer(temp.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    private fun awaitInput(encoder: MediaCodec): Int {
        repeat(500) {
            val index = encoder.dequeueInputBuffer(10_000)
            if (index >= 0) return index
            drain(false)
        }
        throw IOException("the video encoder stopped taking pictures")
    }

    private fun drain(toEnd: Boolean) {
        val encoder = codec ?: return
        var waits = 0
        while (true) {
            val index = encoder.dequeueOutputBuffer(info, if (toEnd) 10_000L else 0L)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer!!.addTrack(encoder.outputFormat)
                muxer!!.start()
            } else if (index >= 0) {
                val data = encoder.getOutputBuffer(index)
                if (data != null && info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    muxer!!.writeSampleData(track, data, info)
                    written++
                }
                encoder.releaseOutputBuffer(index, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            } else if (!toEnd) return
            else if (++waits > 500) throw IOException("the video encoder did not finish")
        }
    }

    private fun fill(image: Image, frame: Bitmap) {
        val (yPlane, uPlane, vPlane) = image.planes
        val rows = IntArray(width * 2)
        for (top in 0 until height step 2) {
            frame.getPixels(rows, 0, width, 0, top, width, 2)
            for (i in rows.indices) {
                val c = rows[i]
                val y = ((66 * (c shr 16 and 255) + 129 * (c shr 8 and 255) + 25 * (c and 255) + 128) shr 8) + 16
                yPlane.buffer.put((top + i / width) * yPlane.rowStride + (i % width) * yPlane.pixelStride, y.toByte())
            }
            for (x in 0 until width step 2) {
                val c = rows[x]
                val r = c shr 16 and 255
                val g = c shr 8 and 255
                val b = c and 255
                val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                uPlane.buffer.put(top / 2 * uPlane.rowStride + x / 2 * uPlane.pixelStride, u.toByte())
                vPlane.buffer.put(top / 2 * vPlane.rowStride + x / 2 * vPlane.pixelStride, v.toByte())
            }
        }
    }

    private fun publish(temp: File) {
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, MediaFiles.videoValues())
            ?: throw ExplainedException(R.string.err_gallery_refused, "the gallery refused to create a new file")
        try {
            resolver.openOutputStream(uri)!!.use { out -> temp.inputStream().use { it.copyTo(out) } }
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            throw t
        }
    }
}
