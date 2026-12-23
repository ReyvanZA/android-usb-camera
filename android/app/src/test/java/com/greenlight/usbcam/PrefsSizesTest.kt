package com.greenlight.usbcam

import com.serenegiant.usb.Size
import com.serenegiant.usb.UVCCamera
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PrefsSizesTest {
    private val mjpeg = UVCCamera.UVC_VS_FRAME_MJPEG
    private val yuv = UVCCamera.UVC_VS_FRAME_UNCOMPRESSED
    private fun size(w: Int, h: Int, type: Int, vararg fps: Int) = Size(type, w, h, fps.max(), fps.toList())

    private val big = size(3840, 2160, mjpeg, 30, 15)
    private val bigYuv = size(3840, 2160, yuv, 5)
    private val hd = size(1280, 720, mjpeg, 60, 30)

    @Test fun encodeAndParseRoundTrip() {
        val back = Prefs.parseSize(Prefs.encodeSize(big))!!
        assertEquals(Prefs.sizeKey(big), Prefs.sizeKey(back))
        assertEquals(listOf(30, 15), Prefs.fpsOf(back))
        assertEquals(30, back.fps)
    }

    @Test fun parseRejectsGarbage() {
        assertNull(Prefs.parseSize(""))
        assertNull(Prefs.parseSize("1920x:7|30"))
        assertNull(Prefs.parseSize("axb:7"))
    }

    @Test fun parseWithoutRatesAssumes30() {
        assertEquals(listOf(30), Prefs.fpsOf(Prefs.parseSize("640x480:7")!!))
    }

    @Test fun largestFirstPrefersMjpeg() {
        assertEquals(listOf(big, bigYuv, hd), listOf(hd, bigYuv, big).sortedWith(Prefs.LARGEST_FIRST))
    }

    @Test fun autoPicksTheLargestAtItsTopRate() {
        val m = Prefs.pickMode(listOf(hd, bigYuv, big), "auto", null)!!
        assertEquals(Prefs.sizeKey(big), Prefs.sizeKey(m))
        assertEquals(30, m.fps)
    }

    @Test fun savedResolutionAndRateAreUsed() {
        val m = Prefs.pickMode(listOf(big, hd), Prefs.sizeKey(hd), 30)!!
        assertEquals(1280, m.width)
        assertEquals(30, m.fps)
    }

    @Test fun rateFallsBackToTheNearestLowerThenTheLowest() {
        assertEquals(30, Prefs.pickMode(listOf(hd), Prefs.sizeKey(hd), 50)!!.fps)
        assertEquals(30, Prefs.pickMode(listOf(hd), Prefs.sizeKey(hd), 10)!!.fps)
    }

    @Test fun pickingDoesNotChangeTheSavedList() {
        Prefs.pickMode(listOf(hd), Prefs.sizeKey(hd), 30)
        assertEquals(60, hd.fps)
    }

    @Test fun noModesMeansNoChoice() {
        assertNull(Prefs.pickMode(emptyList(), "auto", null))
    }

    @Test fun lastCameraIsDescribedInTheCurrentLanguage() {
        val saved = "HD Cam\tAcme\t1234:abcd\t1920×1080\t12"
        assertEquals("HD Cam by Acme (1234:abcd), max 1920×1080, 12 modes", Prefs.describeReport(saved, TestTexts()))
        assertEquals("HD Cam von Acme (1234:abcd), max. 1920×1080, 12 Modi", Prefs.describeReport(saved, TestTexts("de")))
        assertEquals("HD Cam (1234:abcd)", Prefs.describeReport("HD Cam\t\t1234:abcd\t\t0", TestTexts()))
    }

    @Test fun lastCameraSavedByAnOlderVersionIsShownAsItWas() {
        assertEquals("HD Cam (1234:abcd), max 1920×1080, 12 modes", Prefs.describeReport("HD Cam (1234:abcd), max 1920×1080, 12 modes", TestTexts()))
        assertEquals("", Prefs.describeReport("", TestTexts()))
    }
}
