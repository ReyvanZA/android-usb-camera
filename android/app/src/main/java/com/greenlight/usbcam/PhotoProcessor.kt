package com.greenlight.usbcam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

object PhotoProcessor {
    fun sharpnessScore(jpeg: ByteArray): Double {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 800) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size,
            BitmapFactory.Options().apply { inSampleSize = sample }) ?: return 0.0
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h); bmp.getPixels(px, 0, w, 0, 0, w, h); bmp.recycle()
        return laplacianVariance(grey(px), w, h)
    }

    fun grey(px: IntArray) = IntArray(px.size) { val c = px[it]; ((c shr 16 and 255) * 77 + (c shr 8 and 255) * 150 + (c and 255) * 29) shr 8 }

    fun laplacianVariance(g: IntArray, w: Int, h: Int): Double {
        var sum = 0.0; var sumSq = 0.0; var n = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val lap = (4 * g[i] - g[i - 1] - g[i + 1] - g[i - w] - g[i + w]).toDouble()
            sum += lap; sumSq += lap * lap; n++
        }
        if (n == 0) return 0.0
        val mean = sum / n
        return sumSq / n - mean * mean
    }

    fun edit(jpeg: ByteArray, sharpen: Float, stamp: String?, rotation: Int, quality: Int): ByteArray {
        if (sharpen <= 0f && stamp == null) return jpeg
        val bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, BitmapFactory.Options().apply { inMutable = true }) ?: return jpeg
        try {
            val w = bmp.width; val h = bmp.height
            if (sharpen > 0f) unsharpBands(w, h, sharpen, max(16, BAND_PIXELS / w),
                read = { y, rows -> IntArray(w * rows).also { bmp.getPixels(it, 0, w, 0, y, w, rows) } },
                write = { y, px -> bmp.setPixels(px, 0, w, 0, y, w, px.size / w) })
            if (stamp != null) drawStamp(bmp, stamp, rotation)
            val out = ByteArrayOutputStream(jpeg.size)
            bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
            return out.toByteArray()
        } finally {
            bmp.recycle()
        }
    }

    private fun drawStamp(bmp: Bitmap, text: String, rotation: Int) {
        val canvas = Canvas(bmp)
        val turned = rotation % 180 != 0
        val shownW = (if (turned) bmp.height else bmp.width).toFloat()
        val shownH = (if (turned) bmp.width else bmp.height).toFloat()
        canvas.translate(bmp.width / 2f, bmp.height / 2f)
        canvas.rotate(-rotation.toFloat())
        canvas.translate(-shownW / 2, -shownH / 2)
        val size = max(12f, min(shownW, shownH) / 28)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.DEFAULT_BOLD
            color = Color.WHITE
            setShadowLayer(size / 8, 0f, 0f, Color.BLACK)
        }
        canvas.drawText(text, shownW - size, shownH - size, paint)
    }

    fun radiusFor(w: Int, h: Int) = max(1, min(w, h) / 900)

    fun unsharpBands(w: Int, h: Int, amount: Float, bandRows: Int, read: (Int, Int) -> IntArray, write: (Int, IntArray) -> Unit) {
        val radius = radiusFor(w, h)
        val margin = 2 * radius
        val step = max(bandRows, margin)
        var heldAt = 0
        var held: IntArray? = null
        var y = 0
        while (y < h) {
            val rows = min(step, h - y)
            val top = max(0, y - margin)
            val bottom = min(h, y + rows + margin)
            val band = unsharp(read(top, bottom - top), w, bottom - top, amount, radius, copy = false)
            held?.let { write(heldAt, it) }
            held = if (top == y && bottom == y + rows) band else band.copyOfRange((y - top) * w, (y - top + rows) * w)
            heldAt = y
            y += rows
        }
        held?.let { write(heldAt, it) }
    }

    fun unsharp(input: IntArray, w: Int, h: Int, amount: Float, radius: Int = radiusFor(w, h), copy: Boolean = true): IntArray {
        val src = if (copy) input.copyOf() else input
        val blur = boxBlur(boxBlur(src, w, h, radius), w, h, radius)
        val a = (amount * 256).toInt()
        for (i in src.indices) {
            val s = src[i]; val b = blur[i]
            val r = clamp(((s shr 16) and 255) + ((((s shr 16) and 255) - ((b shr 16) and 255)) * a shr 8))
            val gg = clamp(((s shr 8) and 255) + ((((s shr 8) and 255) - ((b shr 8) and 255)) * a shr 8))
            val bb = clamp((s and 255) + (((s and 255) - (b and 255)) * a shr 8))
            src[i] = (0xFF shl 24) or (r shl 16) or (gg shl 8) or bb
        }
        return src
    }

    private const val BAND_PIXELS = 1 shl 20

    private fun clamp(v: Int) = if (v < 0) 0 else if (v > 255) 255 else v

    internal fun boxBlur(src: IntArray, w: Int, h: Int, r: Int): IntArray {
        val tmp = IntArray(src.size); val out = IntArray(src.size)
        val div = 2 * r + 1
        for (y in 0 until h) {
            var rs = 0; var gs = 0; var bs = 0
            for (k in -r..r) { val c = src[y * w + min(w - 1, max(0, k))]; rs += c shr 16 and 255; gs += c shr 8 and 255; bs += c and 255 }
            for (x in 0 until w) {
                tmp[y * w + x] = ((rs / div) shl 16) or ((gs / div) shl 8) or (bs / div)
                val add = src[y * w + min(w - 1, x + r + 1)]; val sub = src[y * w + max(0, x - r)]
                rs += (add shr 16 and 255) - (sub shr 16 and 255); gs += (add shr 8 and 255) - (sub shr 8 and 255); bs += (add and 255) - (sub and 255)
            }
        }
        for (x in 0 until w) {
            var rs = 0; var gs = 0; var bs = 0
            for (k in -r..r) { val c = tmp[min(h - 1, max(0, k)) * w + x]; rs += c shr 16 and 255; gs += c shr 8 and 255; bs += c and 255 }
            for (y in 0 until h) {
                out[y * w + x] = ((rs / div) shl 16) or ((gs / div) shl 8) or (bs / div)
                val add = tmp[min(h - 1, y + r + 1) * w + x]; val sub = tmp[max(0, y - r) * w + x]
                rs += (add shr 16 and 255) - (sub shr 16 and 255); gs += (add shr 8 and 255) - (sub shr 8 and 255); bs += (add and 255) - (sub and 255)
            }
        }
        return out
    }
}
