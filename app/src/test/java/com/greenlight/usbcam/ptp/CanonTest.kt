package com.greenlight.usbcam.ptp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class CanonTest {
    @Test fun liveViewOffRestoresWhatTheCameraHadBefore() {
        assertEquals(0L, CanonDriver.evfRestore(0))
        assertEquals(1L, CanonDriver.evfRestore(1))
        assertEquals(1L, CanonDriver.evfRestore(2))
        assertEquals(1L, CanonDriver.evfRestore(3))
    }

    private fun events(block: ByteBuffer.() -> Unit): ByteArray {
        val b = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN)
        b.block()
        b.putInt(8).putInt(0)
        return b.array().copyOf(b.position())
    }

    private fun ByteBuffer.propChanged(prop: Int, value: Int) = putInt(16).putInt(CanonDriver.EV_PropValueChanged).putInt(prop).putInt(value)

    @Test fun stopsUseCanonThirdsAndHalves() {
        assertEquals(0.0, CanonDriver.stops(0), 1e-9)
        assertEquals(1 / 3.0, CanonDriver.stops(3), 1e-9)
        assertEquals(0.5, CanonDriver.stops(4), 1e-9)
        assertEquals(2 / 3.0, CanonDriver.stops(5), 1e-9)
        assertEquals(-1 / 3.0, CanonDriver.stops(-3), 1e-9)
        assertEquals(2.0, CanonDriver.stops(16), 1e-9)
    }

    @Test fun shutterCodes() {
        assertEquals("1/250", CanonDriver.choice(SettingKey.SHUTTER, 0x78).label)
        assertEquals("1\"", CanonDriver.choice(SettingKey.SHUTTER, 0x38).label)
        assertTrue(CanonDriver.choice(SettingKey.SHUTTER, 0x0C).isBulb)
        assertEquals("Auto", CanonDriver.choice(SettingKey.SHUTTER, 0).label)
    }

    @Test fun apertureIsoAndEvCodes() {
        assertEquals("f/5.6", CanonDriver.choice(SettingKey.APERTURE, 0x30).label)
        assertEquals("f/--", CanonDriver.choice(SettingKey.APERTURE, 0xFF).label)
        assertEquals("ISO 100", CanonDriver.choice(SettingKey.ISO, 0x48).label)
        assertEquals("ISO 1600", CanonDriver.choice(SettingKey.ISO, 0x68).label)
        assertEquals("ISO Auto", CanonDriver.choice(SettingKey.ISO, 0).label)
        assertEquals("−⅓", CanonDriver.choice(SettingKey.EV, 0xFD).label)
        assertEquals("+1", CanonDriver.choice(SettingKey.EV, 0x08).label)
    }

    @Test fun modeAndUnknownCodes() {
        assertEquals("M", CanonDriver.choice(SettingKey.MODE, 3).label)
        assertEquals("Mode 99", CanonDriver.choice(SettingKey.MODE, 99).label)
    }

    @Test fun propertyChange() {
        val e = CanonEvents.parse(events { propChanged(CanonDriver.DPC_ShutterSpeed, 0x78) })
        assertEquals(0x78L, e.values[CanonDriver.DPC_ShutterSpeed])
    }

    @Test fun allowedValuesInAnyElementSize() {
        val data = events {
            putInt(20 + 3 * 4).putInt(CanonDriver.EV_AvailListChanged).putInt(CanonDriver.DPC_ISOSpeed).putInt(3).putInt(3)
                .putInt(0).putInt(0x48).putInt(0x50)
            putInt(20 + 2 * 2).putInt(CanonDriver.EV_AvailListChanged).putInt(CanonDriver.DPC_Aperture).putInt(2).putInt(2)
                .putShort(0x30).putShort(0x38)
        }
        val e = CanonEvents.parse(data)
        assertEquals(listOf(0L, 0x48L, 0x50L), e.lists[CanonDriver.DPC_ISOSpeed])
        assertEquals(listOf(0x30L, 0x38L), e.lists[CanonDriver.DPC_Aperture])
    }

    @Test fun malformedListIsIgnoredNotFatal() {
        val data = events {
            putInt(20).putInt(CanonDriver.EV_AvailListChanged).putInt(CanonDriver.DPC_ISOSpeed).putInt(3).putInt(7)
            propChanged(CanonDriver.DPC_Aperture, 0x30)
        }
        val e = CanonEvents.parse(data)
        assertNull(e.lists[CanonDriver.DPC_ISOSpeed])
        assertEquals(0x30L, e.values[CanonDriver.DPC_Aperture])
    }

    @Test fun recordLongerThanBufferStopsParsing() {
        val data = events { putInt(4000).putInt(CanonDriver.EV_PropValueChanged).putInt(1).putInt(2) }
        assertTrue(CanonEvents.parse(data).values.isEmpty())
    }

    @Test fun newFileWithName() {
        val data = events {
            val start = position()
            putInt(0x38).putInt(CanonDriver.EV_ObjectAddedEx).putInt(0x1234).putInt(0).putShort(Ptp.OFC_EXIF_JPEG.toShort())
            position(start + 0x28)
            put("IMG_0001.JPG".toByteArray()).put(0)
            position(start + 0x38)
        }
        val obj = CanonEvents.parse(data).objects.single()
        assertEquals(0x1234, obj.handle)
        assertEquals("IMG_0001.JPG", obj.name)
        assertEquals(true, obj.jpeg)
    }

    @Test fun rawFileIsNotJpegAndFoldersAreSkipped() {
        val data = events {
            var start = position()
            putInt(0x38).putInt(CanonDriver.EV_ObjectAddedEx).putInt(1).putInt(0).putShort(0xB103.toShort())
            position(start + 0x28); put("IMG_0002.CR3".toByteArray()).put(0); position(start + 0x38)
            start = position()
            putInt(0x38).putInt(CanonDriver.EV_ObjectAddedEx).putInt(2).putInt(0).putShort(Ptp.OFC_Association.toShort())
            position(start + 0x38)
        }
        val obj = CanonEvents.parse(data).objects.single()
        assertEquals(1, obj.handle)
        assertFalse(obj.jpeg!!)
    }

    @Test fun emptyDataHasNoEvents() {
        val e = CanonEvents.parse(ByteArray(0))
        assertTrue(e.values.isEmpty() && e.lists.isEmpty() && e.objects.isEmpty())
    }

    private fun evfBlock(size: Int, type: Int, payload: ByteArray): ByteArray =
        ByteBuffer.allocate(8 + payload.size).order(ByteOrder.LITTLE_ENDIAN).putInt(size).putInt(type).put(payload).array()

    @Test fun liveViewPictureIsTakenFromItsBlock() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 0xFF.toByte(), 0xD9.toByte())
        val data = evfBlock(12, 9, ByteArray(4)) + evfBlock(8 + jpeg.size, 1, jpeg)
        assertTrue(jpeg.contentEquals(CanonDriver.evfJpeg(data)))
    }

    @Test fun liveViewBlockWithAnImpossibleSizeIsIgnored() {
        assertNull(CanonDriver.evfJpeg(evfBlock(0x7FFFFFF0, 1, ByteArray(16))))
        assertNull(CanonDriver.evfJpeg(evfBlock(12, 9, ByteArray(4)) + evfBlock(0x7FFFFFF8, 1, ByteArray(16))))
        assertNull(CanonDriver.evfJpeg(evfBlock(-1, 1, ByteArray(16))))
        assertNull(CanonDriver.evfJpeg(ByteArray(3)))
    }
}
