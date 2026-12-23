package com.greenlight.usbcam.ptp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun capturedImageIsHandedOutOnce() {
        val slot = SonyDriver.CapturedSlot()
        assertFalse(slot.shouldOffer(false))
        assertTrue(slot.shouldOffer(true))
        slot.offered()
        assertFalse(slot.shouldOffer(true))
        slot.downloaded()
        assertTrue(slot.shouldOffer(true))
        slot.offered()
        assertFalse(slot.shouldOffer(false))
        assertTrue(slot.shouldOffer(true))
    }

    @Test fun failedDownloadIsRetriedAFewTimesOnly() {
        val slot = SonyDriver.CapturedSlot(maxFailures = 3)
        repeat(2) {
            assertTrue(slot.shouldOffer(true))
            slot.offered()
            slot.failed()
        }
        assertTrue(slot.shouldOffer(true))
        slot.offered()
        slot.failed()
        assertFalse(slot.shouldOffer(true))
        assertFalse(slot.shouldOffer(false))
        assertTrue(slot.shouldOffer(true))
    }

    @Test fun modes() {
        assertEquals("A", SonyDriver.choice(SettingKey.MODE, 3).label)
        assertEquals("AF-C", SonyDriver.choice(SettingKey.FOCUS, 0x8004).label)
    }

    @Test fun olderBodiesTreatEnabledSettingsAsWritable() {
        assertTrue(SonyDriver.writable(false, SonyDriver.DPC_ISO, getSet = 0, flag = 1))
        assertFalse(SonyDriver.writable(false, SonyDriver.DPC_ISO, getSet = 0, flag = 0))
        assertTrue(SonyDriver.writable(false, Ptp.DPC_FlashMode, getSet = 0, flag = 0))
        assertTrue(SonyDriver.writable(false, Ptp.DPC_FocusMode, getSet = 0, flag = 2))
        assertFalse(SonyDriver.writable(false, Ptp.DPC_FNumber, getSet = 0, flag = 2))
        assertTrue(SonyDriver.writable(false, SonyDriver.CTL_HalfPress, getSet = 0x81, flag = 0))
    }

    @Test fun newerBodiesNeedBothFlags() {
        assertTrue(SonyDriver.writable(true, SonyDriver.DPC_ISO, getSet = 1, flag = 1))
        assertFalse(SonyDriver.writable(true, SonyDriver.DPC_ISO, getSet = 0, flag = 1))
        assertFalse(SonyDriver.writable(true, SonyDriver.DPC_ISO, getSet = 1, flag = 2))
    }

    @Test fun protocolVersionIsReadFromTheFirstTwoBytes() {
        assertEquals(0x12C, SonyDriver.protocolVersion(byteArrayOf(0x2C, 0x01, 0, 0)))
        assertEquals(0xC8, SonyDriver.protocolVersion(byteArrayOf(0xC8.toByte(), 0)))
        assertEquals(0xC8, SonyDriver.protocolVersion(ByteArray(0)))
    }

    @Test fun positionsRiseWithAPlusStep() {
        fun p(key: SettingKey, n: Double) = SonyDriver.position(key, n, false)!!
        assertTrue(p(SettingKey.SHUTTER, 1 / 250.0) > p(SettingKey.SHUTTER, 1 / 125.0))
        assertEquals(3.0, p(SettingKey.SHUTTER, 1 / 250.0) - p(SettingKey.SHUTTER, 1 / 125.0), 0.05)
        assertEquals(3.0, p(SettingKey.APERTURE, 8.0) - p(SettingKey.APERTURE, 5.6), 0.1)
        assertEquals(1.0, p(SettingKey.EV, 0.33) - p(SettingKey.EV, 0.0), 0.02)
        assertTrue(SonyDriver.position(SettingKey.SHUTTER, null, true)!! < p(SettingKey.SHUTTER, 30.0))
        assertEquals(null, SonyDriver.position(SettingKey.WB, 1.0, false))
    }

    @Test fun syntheticWholeSecondsUseTenths() {
        assertEquals("30\"", SonyDriver.choice(SettingKey.SHUTTER, (300L shl 16) or 10).label)
    }

    private fun liveData(offset: Int, length: Int, payload: ByteArray): ByteArray =
        java.nio.ByteBuffer.allocate(16 + payload.size).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            .putInt(offset).putInt(length).putLong(0).put(payload).array()

    @Test fun liveViewPictureIsCutFromItsOffsetAndLength() {
        val picture = byteArrayOf(9, 8, 7, 6)
        assertTrue(picture.contentEquals(SonyDriver.liveJpeg(liveData(16, 4, picture))))
    }

    @Test fun liveViewWithAnImpossibleLengthIsIgnored() {
        assertEquals(null, SonyDriver.liveJpeg(liveData(16, 0x7FFFFFF8, ByteArray(8))))
        assertEquals(null, SonyDriver.liveJpeg(liveData(0x7FFFFFF0, 0x7FFFFFF0, ByteArray(8))))
        assertEquals(null, SonyDriver.liveJpeg(liveData(-4, 8, ByteArray(8))))
        assertEquals(null, SonyDriver.liveJpeg(ByteArray(5)))
    }
}
