package com.greenlight.usbcam.remote

import com.greenlight.usbcam.ptp.Choice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BracketTest {
    private val shutters = listOf(
        Choice(1, "Bulb"),
        Choice(2, "1/250", 1 / 250.0),
        Choice(3, "1/125", 1 / 125.0),
        Choice(4, "1/60", 1 / 60.0),
        Choice(5, "1/30", 1 / 30.0),
    )
    private val evs = listOf(-2.0, -1.0, 0.0, 1.0, 2.0).mapIndexed { i, v -> Choice(i.toLong(), "$v", v) }

    @Test fun shutterStepsByStops() {
        assertEquals(4L, Bracket.nearestShutter(shutters, 1 / 125.0 * 2)!!.raw)
        assertEquals(2L, Bracket.nearestShutter(shutters, 1 / 125.0 / 2)!!.raw)
        assertEquals(5L, Bracket.nearestShutter(shutters, 1.0)!!.raw)
    }

    @Test fun bulbIsNeverPickedForBracketing() {
        assertEquals(2L, Bracket.nearestShutter(shutters, 1e-6)!!.raw)
        assertNull(Bracket.nearestShutter(listOf(Choice(1, "Bulb")), 1.0))
    }

    @Test fun evClampsToTheEnds() {
        assertEquals(4L, Bracket.nearestEv(evs, 3.0)!!.raw)
        assertEquals(1L, Bracket.nearestEv(evs, -1.1)!!.raw)
    }

    @Test fun timeoutCoversTheLongestBracketedExposure() {
        assertEquals(36_000L, Bracket.captureTimeoutMs(30.0, 0.0))
        assertEquals(126_000L, Bracket.captureTimeoutMs(30.0, 2.0))
        assertEquals(36_000L, Bracket.captureTimeoutMs(30.0, -2.0))
        assertEquals(7_000L, Bracket.captureTimeoutMs(null, 0.0))
    }
}
