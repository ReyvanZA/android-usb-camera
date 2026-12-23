package com.greenlight.usbcam

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewGeometryTest {
    private fun geo(rotation: Int, fill: Boolean = false) = PreviewGeometry(1920f, 1080f, 1920f, 1080f, rotation, fill)

    @Test fun panLimitKeepsTheViewInsideTheFrame() {
        assertEquals(0f, PreviewGeometry.panLimit(1f), 1e-6f)
        assertEquals(0.5f, PreviewGeometry.panLimit(2f), 1e-6f)
        assertEquals(0.75f, PreviewGeometry.panLimit(4f), 1e-6f)
    }

    @Test fun dragRightMovesThePictureRight() {
        val (dx, dy) = geo(0).panDelta(960f, 0f, 2f, mirror = false)
        assertEquals(-0.5f, dx, 1e-6f)
        assertEquals(0f, dy, 1e-6f)
    }

    @Test fun dragDownMovesTheCentreUp() {
        val (_, dy) = geo(0).panDelta(0f, 540f, 2f, mirror = false)
        assertEquals(0.5f, dy, 1e-6f)
    }

    @Test fun mirrorFlipsHorizontalDrag() {
        val (dx, _) = geo(0).panDelta(960f, 0f, 2f, mirror = true)
        assertEquals(0.5f, dx, 1e-6f)
    }

    @Test fun rotationTurnsTheDrag() {
        val upright = geo(0).panDelta(0f, 100f, 2f, mirror = false)
        val turned = geo(180).panDelta(0f, -100f, 2f, mirror = false)
        assertEquals(upright.first, turned.first, 1e-6f)
        assertEquals(upright.second, turned.second, 1e-6f)
        val (dx90, dy90) = geo(90).panDelta(0f, 100f, 2f, mirror = false)
        assertEquals(0f, dy90, 1e-6f)
        assertEquals(true, dx90 < 0f)
    }

    @Test fun shownAspectFollowsRotation() {
        assertEquals(16f / 9f, geo(0).shownAspect, 1e-4f)
        assertEquals(9f / 16f, geo(90).shownAspect, 1e-4f)
    }
}
