package com.greenlight.usbcam.ptp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OlympusTest {
    @Test fun shutterIsAFraction() {
        assertEquals("1/250", OlympusDriver.decode(SettingKey.SHUTTER, (1L shl 16) or 250).label)
        assertEquals("1.3\"", OlympusDriver.decode(SettingKey.SHUTTER, (13L shl 16) or 10).label)
        assertEquals(60.0, OlympusDriver.decode(SettingKey.SHUTTER, (600L shl 16) or 10).number!!, 0.0)
        assertEquals("?", OlympusDriver.decode(SettingKey.SHUTTER, 5L shl 16).label)
    }

    @Test fun specialShutterValues() {
        assertTrue(OlympusDriver.decode(SettingKey.SHUTTER, 0xFFFFFFFCL).isBulb)
        assertEquals("Time", OlympusDriver.decode(SettingKey.SHUTTER, 0xFFFFFFFBL).label)
        assertEquals("Composite", OlympusDriver.decode(SettingKey.SHUTTER, 0xFFFFFFFAL).label)
        assertNull(OlympusDriver.decode(SettingKey.SHUTTER, 0xFFFFFFFFL).number)
    }

    @Test fun apertureAndIso() {
        assertEquals("f/2.8", OlympusDriver.decode(SettingKey.APERTURE, 28).label)
        assertEquals("ISO 200", OlympusDriver.decode(SettingKey.ISO, 200).label)
        assertEquals("ISO Auto", OlympusDriver.decode(SettingKey.ISO, 0xFFFF).label)
        assertNull(OlympusDriver.decode(SettingKey.ISO, 0xFFFD).number)
    }

    @Test fun onlyOmdAndOmSystemBodiesMatch() {
        assertTrue(OlympusDriver.matches("OLYMPUS", "E-M1MarkII"))
        assertTrue(OlympusDriver.matches("OMSYSTEM", "OM-1"))
        assertTrue(OlympusDriver.matches("Olympus ", "E-M5"))
        assertFalse(OlympusDriver.matches("OLYMPUS", "E-520"))
        assertFalse(OlympusDriver.matches("NIKON", "OM-1"))
    }

    @Test fun focusDriveSizes() {
        assertEquals(0x03, OlympusDriver.driveSize(-1))
        assertEquals(0x0E, OlympusDriver.driveSize(2))
        assertEquals(0x3C, OlympusDriver.driveSize(3))
    }
}
