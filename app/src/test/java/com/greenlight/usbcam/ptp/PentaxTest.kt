package com.greenlight.usbcam.ptp

import com.greenlight.usbcam.ptp.CameraDriver.Companion.Family
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PentaxTest {
    @Test fun shutterKeepsTheDivisorInTheHighHalf() {
        assertEquals("1/250", PentaxDriver.shutter((250L shl 32) or 1).label)
        assertEquals(1 / 250.0, PentaxDriver.shutter((250L shl 32) or 1).number!!, 1e-9)
        assertEquals("30\"", PentaxDriver.shutter((1L shl 32) or 30).label)
        assertEquals(0.3, PentaxDriver.shutter((10L shl 32) or 3).number!!, 1e-9)
    }

    @Test fun autoAndBrokenValuesHaveNoNumber() {
        assertEquals("Auto", PentaxDriver.shutter(0).label)
        assertNull(PentaxDriver.shutter(0).number)
        assertEquals("?", PentaxDriver.shutter(250L shl 32).label)
        assertEquals("?", PentaxDriver.shutter(30).label)
    }

    @Test fun pentaxAndRicohBodiesMatch() {
        assertTrue(PentaxDriver.matches(Ptp.VENDOR_PENTAX, 6))
        assertTrue(PentaxDriver.matches(Ptp.VENDOR_PENTAX_OLD, 6))
        assertTrue(PentaxDriver.matches(Ptp.VENDOR_RICOH, 6))
        assertTrue(PentaxDriver.matches(0x1234, PentaxDriver.EXTENSION))
        assertFalse(PentaxDriver.matches(Ptp.VENDOR_FUJI, 6))
    }

    @Test fun pentaxIsPickedLast() {
        val none = emptySet<Int>()
        assertEquals(Family.PENTAX, CameraDriver.pick(Ptp.VENDOR_PENTAX, 6, none, none, "RICOH IMAGING", "PENTAX K-1") { false })
        assertEquals(Family.NIKON, CameraDriver.pick(Ptp.VENDOR_NIKON, PentaxDriver.EXTENSION, none, none, "", "") { false })
    }
}
