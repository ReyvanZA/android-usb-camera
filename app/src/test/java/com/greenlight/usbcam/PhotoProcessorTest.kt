package com.greenlight.usbcam

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoProcessorTest {
    private val w = 16
    private val h = 16
    private fun rgb(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    private fun flat(v: Int) = IntArray(w * h) { rgb(v) }
    private fun edge() = IntArray(w * h) { if (it % w < w / 2) rgb(60) else rgb(200) }
    private fun checker() = IntArray(w * h) { if ((it % w + it / w) % 2 == 0) rgb(0) else rgb(255) }

    @Test fun blurLeavesAFlatImageAlone() {
        val out = PhotoProcessor.boxBlur(flat(128), w, h, 2)
        assertTrue(out.all { it and 0xFFFFFF == rgb(128) and 0xFFFFFF })
    }

    @Test fun zeroAmountChangesNothing() {
        val src = edge()
        assertArrayEquals(src, PhotoProcessor.unsharp(src, w, h, 0f))
    }

    @Test fun sharpeningIncreasesEdgeContrast() {
        val src = edge()
        val out = PhotoProcessor.unsharp(src, w, h, 1f)
        val row = 8 * w
        assertTrue((out[row + w / 2 - 1] and 0xFF) < 60)
        assertTrue((out[row + w / 2] and 0xFF) > 200)
        assertEquals(src[row] and 0xFF, out[row] and 0xFF)
    }

    @Test fun sharpeningDoesNotTouchTheInput() {
        val src = edge()
        val copy = src.copyOf()
        PhotoProcessor.unsharp(src, w, h, 1.5f)
        assertArrayEquals(copy, src)
    }

    @Test fun bandsGiveTheSameResultAsTheWholeImage() {
        val bw = 37; val bh = 2000
        val rnd = java.util.Random(7)
        val src = IntArray(bw * bh) { (0xFF shl 24) or rnd.nextInt(0x1000000) }
        val whole = PhotoProcessor.unsharp(src, bw, bh, 1.2f)
        for (rows in listOf(1, 3, 16, 64, 333, 5000)) {
            val image = src.copyOf()
            var peak = 0
            PhotoProcessor.unsharpBands(bw, bh, 1.2f, rows,
                read = { y, n -> peak = maxOf(peak, n); image.copyOfRange(y * bw, (y + n) * bw) },
                write = { y, px -> System.arraycopy(px, 0, image, y * bw, px.size) })
            assertArrayEquals("band of $rows rows", whole, image)
            if (rows < bh) assertTrue(peak < bh)
        }
    }

    @Test fun bandsHandleAWideBlurRadius() {
        val bw = 1900; val bh = 1900
        assertEquals(2, PhotoProcessor.radiusFor(bw, bh))
        val src = IntArray(bw * bh) { val v = (it % bw * 7 + it / bw * 13) and 255; rgb(v) }
        val whole = PhotoProcessor.unsharp(src, bw, bh, 0.8f)
        val image = src.copyOf()
        PhotoProcessor.unsharpBands(bw, bh, 0.8f, 100,
            read = { y, n -> image.copyOfRange(y * bw, (y + n) * bw) },
            write = { y, px -> System.arraycopy(px, 0, image, y * bw, px.size) })
        assertArrayEquals(whole, image)
    }

    @Test fun sharpnessScoreRanksDetailAboveBlur() {
        val sharp = PhotoProcessor.laplacianVariance(PhotoProcessor.grey(checker()), w, h)
        val soft = PhotoProcessor.laplacianVariance(PhotoProcessor.grey(PhotoProcessor.boxBlur(checker(), w, h, 1)), w, h)
        assertTrue(sharp > soft)
        assertEquals(0.0, PhotoProcessor.laplacianVariance(PhotoProcessor.grey(flat(90)), w, h), 1e-9)
    }

    @Test fun tinyImagesScoreZero() {
        assertEquals(0.0, PhotoProcessor.laplacianVariance(IntArray(4), 2, 2), 1e-9)
    }
}
