package com.greenlight.usbcam.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistogramTest {
    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test fun blackAndWhiteLandInEndBins() {
        val h = Histogram.fromPixels(intArrayOf(rgb(0, 0, 0), rgb(255, 255, 255)))
        assertEquals(1, h.luma[0])
        assertEquals(1, h.luma[255])
        assertEquals(2, h.samples)
    }

    @Test fun lumaWeightsGreenHighest() {
        val h = Histogram.fromPixels(intArrayOf(rgb(0, 255, 0), rgb(255, 0, 0), rgb(0, 0, 255)))
        val order = h.luma.withIndex().filter { it.value > 0 }.map { it.index }
        assertEquals(3, order.size)
        assertTrue(order[0] < order[1] && order[1] < order[2])
        assertEquals(1, h.green[255])
        assertEquals(1, h.red[255])
        assertEquals(1, h.blue[255])
    }

    @Test fun clippingFractions() {
        val px = IntArray(100) { if (it < 10) rgb(255, 255, 255) else if (it < 15) rgb(0, 0, 0) else rgb(128, 128, 128) }
        val h = Histogram.fromPixels(px)
        assertEquals(0.10f, h.highlightsClipped, 0.001f)
        assertEquals(0.05f, h.shadowsClipped, 0.001f)
    }

    @Test fun emptyIsSafe() {
        val h = Histogram.fromPixels(IntArray(0))
        assertEquals(0f, h.highlightsClipped, 0f)
        assertEquals(1, Histogram.smoothMax(h.luma))
    }

    @Test fun smoothMaxIgnoresSpikes() {
        val bins = IntArray(256) { 10 }
        bins[0] = 100000
        bins[1] = 90000
        assertEquals(10, Histogram.smoothMax(bins))
    }
}
