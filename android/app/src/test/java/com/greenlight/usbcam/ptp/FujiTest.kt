package com.greenlight.usbcam.ptp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FujiTest {
    @Test fun shutterIsInMicroseconds() {
        assertEquals("1/250", FujiDriver.shutter(3906).label)
        assertEquals(1 / 256.0, FujiDriver.shutter(3906).number!!, 1e-4)
        assertEquals("30\"", FujiDriver.shutter(32_000_000).label)
        assertEquals("1/8000", FujiDriver.shutter(122).label)
        assertEquals("1.3\"", FujiDriver.shutter(1_259_921).label)
    }

    @Test fun longShutterTimesUseTheTable() {
        assertEquals(60.0, FujiDriver.shutter(64_000_000).number!!, 0.0)
        assertEquals(120.0, FujiDriver.shutter(64_000_030).number!!, 0.0)
        assertEquals(3600.0, FujiDriver.shutter(64_000_180).number!!, 0.0)
        assertNull(FujiDriver.shutter(64_000_999).number)
    }

    @Test fun bulbAndZero() {
        assertTrue(FujiDriver.shutter(0xFFFFFFFFL).isBulb)
        assertTrue(FujiDriver.shutter(-1).isBulb)
        assertEquals("?", FujiDriver.shutter(0).label)
    }

    @Test fun isoAutoHasNoNumber() {
        assertEquals("ISO 800", FujiDriver.iso(800).label)
        assertEquals(800.0, FujiDriver.iso(800).number!!, 0.0)
        assertNull(FujiDriver.iso(-1).number)
        assertNull(FujiDriver.iso(0x80000003L).number)
        assertEquals(51200.0, FujiDriver.iso(0x40000000L or 51200).number!!, 0.0)
    }

    @Test fun driverNeedsTheRemoteProperties() {
        assertTrue(FujiDriver.matches(setOf(0x5001, FujiDriver.DPC_PriorityMode)))
        assertTrue(FujiDriver.matches(setOf(FujiDriver.DPC_Action)))
        assertFalse(FujiDriver.matches(setOf(0x5001, 0x500D)))
    }

    @Test fun newFilesAreFoundByComparingTheCardBeforeAndAfter() {
        assertEquals(listOf(7, 9), FujiDriver.newHandles(setOf(1, 2, 3), setOf(9, 1, 2, 3, 7)))
        assertEquals(emptyList<Int>(), FujiDriver.newHandles(setOf(1, 2), setOf(1, 2)))
    }
}
