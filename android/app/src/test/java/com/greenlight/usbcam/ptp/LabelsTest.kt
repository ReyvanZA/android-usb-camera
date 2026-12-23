package com.greenlight.usbcam.ptp

import org.junit.Assert.assertEquals
import org.junit.Test

class LabelsTest {
    @Test fun shutterSpeeds() {
        assertEquals("1/250", Labels.shutter(1 / 256.0))
        assertEquals("1/8000", Labels.shutter(1 / 8192.0))
        assertEquals("1/4", Labels.shutter(0.25))
        assertEquals("2.5\"", Labels.shutter(2.52))
        assertEquals("30\"", Labels.shutter(32.0))
        assertEquals("120\"", Labels.shutter(120.0))
        assertEquals("?", Labels.shutter(0.0))
    }

    @Test fun apertures() {
        assertEquals("f/5.6", Labels.aperture(5.66))
        assertEquals("f/11", Labels.aperture(11.3))
        assertEquals("f/2.8", Labels.aperture(2.83))
        assertEquals("f/8", Labels.aperture(8.0))
        assertEquals("?", Labels.aperture(0.0))
    }

    @Test fun isoSnapsToNominal() {
        assertEquals(125, Labels.nominalIso(126.0))
        assertEquals(6400, Labels.nominalIso(6400.0))
        assertEquals("ISO 100", Labels.iso(101.0))
    }

    @Test fun exposureCompensation() {
        assertEquals("0", Labels.ev(0.0))
        assertEquals("0", Labels.ev(0.04))
        assertEquals("+⅓", Labels.ev(1 / 3.0))
        assertEquals("+½", Labels.ev(0.5))
        assertEquals("−1⅔", Labels.ev(-5 / 3.0))
        assertEquals("+2", Labels.ev(2.0))
        assertEquals("+1", Labels.ev(0.95))
    }

    @Test fun durations() {
        assertEquals("5 s", Labels.seconds(5.0))
        assertEquals("2.5 s", Labels.seconds(2.5))
        assertEquals("1:30", Labels.seconds(90.0))
        assertEquals("1:01:01", Labels.seconds(3661.0))
    }

    @Test fun unknownEnumsShowTheirCode() {
        assertEquals("Daylight", Labels.whiteBalance(4))
        assertEquals("WB 9999", Labels.whiteBalance(0x9999))
        assertEquals("M", Labels.program(1))
        assertEquals("AF-C", Labels.focusMode(0x8011))
    }
}
