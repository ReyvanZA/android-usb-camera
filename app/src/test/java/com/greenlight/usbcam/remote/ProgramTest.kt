package com.greenlight.usbcam.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgramTest {
    @Test fun defaultIsASingleShot() {
        val p = Program()
        assertTrue(p.isSingle)
        assertFalse(p.isLong)
        assertEquals("Single shot", p.summary())
    }

    @Test fun longProgramsKeepThePhoneAwake() {
        assertTrue(Program(frames = 0, intervalS = 5.0).isLong)
        assertTrue(Program(delayS = 30).isLong)
        assertTrue(Program(bulbS = 30.0).isLong)
        assertFalse(Program(delayS = 10).isLong)
        assertFalse(Program(bracket = 5).isLong)
    }

    @Test fun summaries() {
        assertEquals("10 s delay", Program(delayS = 10).summary())
        assertEquals("300 × 5 s", Program(frames = 300, intervalS = 5.0).summary())
        assertEquals("∞ × 32 s · bulb 30 s", Program(frames = 0, intervalS = 32.0, bulbS = 30.0).summary())
        assertEquals("bracket 5 @ 1 EV", Program(bracket = 5).summary())
        assertEquals("15 shots · focus +3", Program(frames = 15, focusSteps = 3).summary())
    }

    @Test fun bracketOrder() {
        assertEquals(listOf(0.0), Program.bracketOffsets(1, 1.0))
        assertEquals(listOf(0.0, -1.0, 1.0), Program.bracketOffsets(3, 1.0))
        assertEquals(listOf(0.0, -1.0, 1.0, -2.0, 2.0), Program.bracketOffsets(5, 1.0))
        assertEquals(9, Program.bracketOffsets(9, 1 / 3.0).size)
        assertEquals(4 / 3.0, Program.bracketOffsets(9, 1 / 3.0).max(), 1e-9)
    }
}
