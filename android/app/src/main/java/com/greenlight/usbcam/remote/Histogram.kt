package com.greenlight.usbcam.remote

import android.graphics.Bitmap

class Histogram(val luma: IntArray, val red: IntArray, val green: IntArray, val blue: IntArray, val samples: Int) {

    val shadowsClipped get() = fraction(luma, 0, 2)
    val highlightsClipped get() = fraction(luma, 253, 255)

    val channelHighlightsClipped get() = maxOf(fraction(red, 254, 255), fraction(green, 254, 255), fraction(blue, 254, 255))

    private fun fraction(bins: IntArray, from: Int, to: Int): Float {
        if (samples == 0) return 0f
        var n = 0
        for (i in from..to) n += bins[i]
        return n.toFloat() / samples
    }

    companion object {
        const val BINS = 256

        fun fromPixels(pixels: IntArray, count: Int = pixels.size): Histogram {
            val l = IntArray(BINS); val r = IntArray(BINS); val g = IntArray(BINS); val b = IntArray(BINS)
            for (i in 0 until count) {
                val p = pixels[i]
                val pr = (p shr 16) and 0xFF
                val pg = (p shr 8) and 0xFF
                val pb = p and 0xFF
                r[pr]++; g[pg]++; b[pb]++
                l[(pr * 77 + pg * 150 + pb * 29) shr 8]++
            }
            return Histogram(l, r, g, b, count)
        }

        fun fromBitmap(bmp: Bitmap, maxSamples: Int = 40_000): Histogram {
            val w = bmp.width
            val h = bmp.height
            if (w == 0 || h == 0) return fromPixels(IntArray(0))
            var step = 1
            while ((w / step) * (h / step) > maxSamples) step++
            val row = IntArray(w)
            val picked = IntArray((w / step + 1) * (h / step + 1))
            var n = 0
            var y = 0
            while (y < h) {
                bmp.getPixels(row, 0, w, 0, y, w, 1)
                var x = 0
                while (x < w) { picked[n++] = row[x]; x += step }
                y += step
            }
            return fromPixels(picked, n)
        }

        fun smoothMax(bins: IntArray): Int {
            val sorted = bins.sortedDescending()
            return maxOf(1, sorted.getOrElse(2) { sorted[0] })
        }
    }
}
