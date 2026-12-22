package com.greenlight.usbcam.ptp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PanasonicTest {
    private fun listing(size: Int, current: Long, values: List<Long>, headerWords: Int = 6): ByteArray {
        val b = ByteBuffer.allocate(8 + headerWords * 4 + size + 4 + values.size * size).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(0x02000020).putInt(headerWords)
        repeat(headerWords) { b.putInt(0) }
        fun put(v: Long) { if (size == 2) b.putShort(v.toShort()) else b.putInt(v.toInt()) }
        put(current)
        b.putInt(values.size)
        values.forEach { put(it) }
        return b.array()
    }

    @Test fun listOfFourByteValues() {
        val l = PanasonicDriver.parseList(listing(4, 800, listOf(200, 400, 800, 0xFFFFFFFFL)), 4)!!
        assertEquals(800L, l.current)
        assertEquals(listOf(200L, 400L, 800L, 0xFFFFFFFFL), l.values)
    }

    @Test fun listOfTwoByteValues() {
        val l = PanasonicDriver.parseList(listing(2, 56, listOf(28, 40, 56)), 2)!!
        assertEquals(56L, l.current)
        assertEquals(listOf(28L, 40L, 56L), l.values)
    }

    @Test fun brokenListsAreRejected() {
        assertNull(PanasonicDriver.parseList(ByteArray(10), 4))
        assertNull(PanasonicDriver.parseList(listing(4, 1, listOf(1, 2)).copyOf(40), 4))
        assertNull(PanasonicDriver.parseList(listing(4, 1, listOf(1)), 3))
        val huge = listing(4, 1, listOf(1))
        ByteBuffer.wrap(huge).order(ByteOrder.LITTLE_ENDIAN).putInt(4, 0x7FFFFFFF)
        assertNull(PanasonicDriver.parseList(huge, 4))
    }

    @Test fun singleValues() {
        val four = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putInt(0x02000021).putInt(4).putInt(1600).array()
        val two = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).putInt(0x02000041).putInt(2).putShort(56).array()
        assertEquals(1600L, PanasonicDriver.parseValue(four))
        assertEquals(56L, PanasonicDriver.parseValue(two))
        assertNull(PanasonicDriver.parseValue(ByteArray(6)))
    }

    @Test fun valuesArePackedWithCodeAndSize() {
        assertArrayEquals(byteArrayOf(0x41, 0, 0, 2, 2, 0, 0, 0, 56, 0), PanasonicDriver.packValue(0x02000041, 2, 56))
        assertEquals(12, PanasonicDriver.packValue(0x02000021, 4, 800).size)
    }

    @Test fun shutter() {
        assertEquals("1/250", PanasonicDriver.decode(SettingKey.SHUTTER, 250_000).label)
        assertEquals("2\"", PanasonicDriver.decode(SettingKey.SHUTTER, 0x80000000L or 2000).label)
        assertEquals(1 / 1.3, PanasonicDriver.decode(SettingKey.SHUTTER, 1300).number!!, 1e-6)
        assertTrue(PanasonicDriver.decode(SettingKey.SHUTTER, 0xFFFFFFFFL).isBulb)
        assertEquals("?", PanasonicDriver.decode(SettingKey.SHUTTER, 0).label)
    }

    @Test fun apertureIsoAndCompensation() {
        assertEquals("f/5.6", PanasonicDriver.decode(SettingKey.APERTURE, 56).label)
        assertEquals("ISO 3200", PanasonicDriver.decode(SettingKey.ISO, 3200).label)
        assertNull(PanasonicDriver.decode(SettingKey.ISO, 0xFFFFFFFFL).number)
        assertEquals(1.0, PanasonicDriver.decode(SettingKey.EV, 3).number!!, 1e-9)
        assertEquals(-2 / 3.0, PanasonicDriver.decode(SettingKey.EV, 0x8002).number!!, 1e-9)
        assertEquals(0.0, PanasonicDriver.decode(SettingKey.EV, 0).number!!, 0.0)
    }

    @Test fun focusDriveModes() {
        assertEquals(4, PanasonicDriver.driveMode(-3))
        assertEquals(3, PanasonicDriver.driveMode(-1))
        assertEquals(2, PanasonicDriver.driveMode(1))
        assertEquals(1, PanasonicDriver.driveMode(3))
    }
}
