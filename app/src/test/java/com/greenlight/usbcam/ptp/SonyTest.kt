package com.greenlight.usbcam.ptp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SonyTest {
    @Test fun shutterIsAFraction() {
        val c = SonyDriver.choice(SettingKey.SHUTTER, (1L shl 16) or 250)
        assertEquals("1/250", c.label)
        assertEquals(1 / 250.0, c.number!!, 1e-9)
        assertEquals("2.5\"", SonyDriver.choice(SettingKey.SHUTTER, (25L shl 16) or 10).label)
        assertTrue(SonyDriver.choice(SettingKey.SHUTTER, 0).isBulb)
        assertEquals("?", SonyDriver.choice(SettingKey.SHUTTER, 5L shl 16).label)
    }

    @Test fun isoApertureAndEv() {
        assertEquals("ISO Auto", SonyDriver.choice(SettingKey.ISO, 0xFFFFFF).label)
        assertEquals("ISO 800", SonyDriver.choice(SettingKey.ISO, 800).label)
        assertEquals("f/4", SonyDriver.choice(SettingKey.APERTURE, 400).label)
        assertEquals("−⅔", SonyDriver.choice(SettingKey.EV, (-700).toLong() and 0xFFFF).label)
    }

    @Test fun modes() {
        assertEquals("A", SonyDriver.choice(SettingKey.MODE, 3).label)
        assertEquals("AF-C", SonyDriver.choice(SettingKey.FOCUS, 0x8004).label)
    }
}
