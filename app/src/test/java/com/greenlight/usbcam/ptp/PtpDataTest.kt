package com.greenlight.usbcam.ptp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PtpDataTest {
    private fun buf() = ByteBuffer.allocate(1024).order(ByteOrder.LITTLE_ENDIAN)

    private fun ByteBuffer.ptpString(s: String): ByteBuffer {
        if (s.isEmpty()) return put(0)
        put((s.length + 1).toByte())
        s.forEach { putShort(it.code.toShort()) }
        return putShort(0)
    }

    private fun ByteBuffer.u16Array(vararg v: Int): ByteBuffer {
        putInt(v.size)
        v.forEach { putShort(it.toShort()) }
        return this
    }

    private fun ByteBuffer.bytes() = array().copyOf(position())

    @Test fun readsStringsAndArrays() {
        val r = PtpReader(buf().ptpString("EOS R6").u16Array(0x1001, 0x9116).ptpString("").bytes())
        assertEquals("EOS R6", r.string())
        assertEquals(listOf(0x1001, 0x9116), r.u16Array())
        assertEquals("", r.string())
        assertEquals(0, r.remaining)
    }

    @Test fun signedValuesAreSignExtended() {
        val r = PtpReader(buf().put(-2).putShort(-3).putInt(-4).bytes())
        assertEquals(-2L, r.value(Ptp.DT_INT8))
        assertEquals(-3L, r.value(Ptp.DT_INT16))
        assertEquals(-4L, r.value(Ptp.DT_INT32))
    }

    @Test fun unsignedValuesStayPositive() {
        val r = PtpReader(buf().put(-1).putShort(-1).putInt(-1).bytes())
        assertEquals(0xFFL, r.value(Ptp.DT_UINT8))
        assertEquals(0xFFFFL, r.value(Ptp.DT_UINT16))
        assertEquals(0xFFFFFFFFL, r.value(Ptp.DT_UINT32))
    }

    @Test fun arrayValuesAreSkipped() {
        val r = PtpReader(buf().putInt(3).putShort(1).putShort(2).putShort(3).putShort(42).bytes())
        assertEquals(0L, r.value(0x4000 or Ptp.DT_UINT16))
        assertEquals(42, r.u16())
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownTypeIsRejected() {
        PtpReader(ByteArray(8)).value(0x77)
    }

    @Test fun deviceInfo() {
        val b = buf().putShort(100).putInt(0x0A).putShort(100).ptpString("").putShort(0)
            .u16Array(0x1001, 0x9207).u16Array(0x4002).u16Array(0x5007, 0x500D).u16Array().u16Array(0x3801)
            .ptpString("Nikon Corporation").ptpString("Z 6").ptpString("1.0")
        val info = DeviceInfo(b.bytes())
        assertEquals(0x0AL, info.vendorExtensionId)
        assertTrue(info.supports(0x9207))
        assertFalse(info.supports(0x9201))
        assertEquals(setOf(0x4002), info.events)
        assertEquals(setOf(0x5007, 0x500D), info.properties)
        assertEquals("Nikon Corporation", info.manufacturer)
        assertEquals("Z 6", info.model)
    }

    @Test fun objectInfo() {
        val b = buf().putInt(0x10001).putShort(0x3000).putShort(0).putInt(25_000_000)
            .putShort(0).putInt(0).putInt(0).putInt(0).putInt(0).putInt(0).putInt(0).putInt(0).putShort(0).putInt(0).putInt(0)
            .ptpString("DSC_0001.JPG")
        val oi = ObjectInfo(b.bytes())
        assertEquals(25_000_000L, oi.size)
        assertEquals("DSC_0001.JPG", oi.filename)
        assertTrue(oi.isJpeg)
    }

    @Test fun rawObjectIsNotJpeg() {
        val b = buf().putInt(0x10001).putShort(0x3000).putShort(0).putInt(1)
            .putShort(0).putInt(0).putInt(0).putInt(0).putInt(0).putInt(0).putInt(0).putInt(0).putShort(0).putInt(0).putInt(0)
            .ptpString("DSC_0001.NEF")
        assertFalse(ObjectInfo(b.bytes()).isJpeg)
    }

    @Test fun propDescEnumeration() {
        val b = buf().putShort(0x500D).putShort(6).put(1).putInt(40).putInt(80).put(2).putShort(3).putInt(40).putInt(80).putInt(160)
        val d = PropDesc.parse(PtpReader(b.bytes()))
        assertEquals(80L, d.current)
        assertEquals(listOf(40L, 80L, 160L), d.allowed)
        assertTrue(d.writable)
    }

    @Test fun propDescSignedRange() {
        val b = buf().putShort(0x5010).putShort(3).put(1).putShort(0).putShort(-667).put(1).putShort(-1000).putShort(1000).putShort(333)
        val d = PropDesc.parse(PtpReader(b.bytes()))
        assertEquals(-667L, d.current)
        assertEquals(listOf(-1000L, -667L, -334L, -1L, 332L, 665L, 998L), d.allowed)
    }

    @Test fun propDescHugeRangeIsNotExpanded() {
        val b = buf().putShort(0x5010).putShort(6).put(1).putInt(0).putInt(0).put(1).putInt(0).putInt(100_000).putInt(1)
        assertTrue(PropDesc.parse(PtpReader(b.bytes())).allowed.isEmpty())
    }

    @Test fun propDescReadOnly() {
        val b = buf().putShort(0x5001).putShort(2).put(0).put(100).put(70).put(0)
        val d = PropDesc.parse(PtpReader(b.bytes()))
        assertFalse(d.writable)
        assertEquals(70L, d.current)
    }

    @Test fun sonyPropDescHasEnabledByte() {
        val b = buf().putShort(0x5007).putShort(4).put(2).put(0).putShort(0).putShort(560).put(2).putShort(2).putShort(400).putShort(560)
        val d = PropDesc.parse(PtpReader(b.bytes()), sony = true)
        assertFalse(d.writable)
        assertEquals(560L, d.current)
        assertEquals(listOf(400L, 560L), d.allowed)
    }

    @Test fun sonySecondValueListReplacesTheFirstAndKeepsTheNextPropertyAligned() {
        val b = buf()
            .putShort(0x5007).putShort(4).put(1).put(1).putShort(0).putShort(560)
            .put(2).putShort(3).putShort(280).putShort(400).putShort(560)
            .putShort(2).putShort(400).putShort(560)
            .putShort(0xD21E.toShort()).putShort(6).put(1).put(1).putInt(0).putInt(800)
            .put(2).putShort(2).putInt(400).putInt(800)
        val r = PtpReader(b.bytes())
        val f = PropDesc.parse(r, sony = true, sonyV3 = true)
        val iso = PropDesc.parse(r, sony = true, sonyV3 = true)
        assertEquals(listOf(400L, 560L), f.allowed)
        assertTrue(f.writable)
        assertEquals(0xD21E, iso.code)
        assertEquals(800L, iso.current)
        assertEquals(listOf(400L, 800L), iso.allowed)
        assertEquals(0, r.remaining)
    }

    @Test fun encodeUsesTheTypeSize() {
        assertArrayEquals(byteArrayOf(-1), PropDesc.encode(Ptp.DT_UINT8, 255))
        assertArrayEquals(byteArrayOf(0x34, 0x12), PropDesc.encode(Ptp.DT_UINT16, 0x1234))
        assertArrayEquals(byteArrayOf(-3, -1, -1, -1), PropDesc.encode(Ptp.DT_INT32, -3))
        assertEquals(8, PropDesc.encode(Ptp.DT_UINT64, 1).size)
    }

    @Test fun encodeRoundTripsThroughTheReader() {
        for ((type, v) in listOf(Ptp.DT_INT8 to -5L, Ptp.DT_UINT16 to 65000L, Ptp.DT_INT32 to -100_000L, Ptp.DT_UINT32 to 4_000_000_000L)) {
            assertEquals(v, PtpReader(PropDesc.encode(type, v)).value(type))
        }
    }

    @Test fun jpegInsideVendorBuffer() {
        val data = byteArrayOf(1, 2, 3, 0xFF.toByte(), 0xD8.toByte(), 9, 9, 0xFF.toByte(), 0xD9.toByte(), 0, 0)
        assertArrayEquals(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 9, 9, 0xFF.toByte(), 0xD9.toByte()), extractJpeg(data))
    }

    @Test fun noJpegMeansNull() {
        assertNull(extractJpeg(byteArrayOf(1, 2, 3, 4)))
        assertNull(extractJpeg(ByteArray(0)))
    }

    @Test fun jpegSearchHonoursStartOffset() {
        val data = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0, 0, 0xFF.toByte(), 0xD8.toByte(), 7, 0xFF.toByte(), 0xD9.toByte())
        assertEquals(5, extractJpeg(data, 2)!!.size)
    }

    @Test fun le32IsLittleEndian() {
        assertArrayEquals(byteArrayOf(0x78, 0x56, 0x34, 0x12), le32(0x12345678))
    }

    @Test fun dataSizeIsThePayloadLength() {
        assertEquals(0, PtpConnection.dataSize(12, PtpConnection.MAX_DATA))
        assertEquals(0, PtpConnection.dataSize(4, PtpConnection.MAX_DATA))
        assertEquals(1000, PtpConnection.dataSize(1012, PtpConnection.MAX_DATA))
        assertEquals(PtpConnection.MAX_DATA, PtpConnection.dataSize(PtpConnection.MAX_DATA + 12L, PtpConnection.MAX_DATA))
    }

    @Test fun oversizedDataIsRefusedBeforeAnyMemoryIsTaken() {
        for (length in listOf(PtpConnection.MAX_DATA + 13L, 0x7FFFFFFFL, 0xFFFFFFFFL)) {
            try {
                PtpConnection.dataSize(length, PtpConnection.MAX_DATA)
                throw AssertionError("length $length was accepted")
            } catch (e: java.io.IOException) {
                assertTrue(e.message!!.contains("MB"))
            }
        }
    }

    @Test fun downloadLimitFollowsTheHeapWithinBounds() {
        assertEquals(PtpConnection.MAX_DATA, PtpConnection.downloadLimit(16L shl 20))
        assertEquals(128 shl 20, PtpConnection.downloadLimit(256L shl 20))
        assertEquals(Int.MAX_VALUE - 64, PtpConnection.downloadLimit(64L shl 30))
    }

    @Test fun monotonicClockNeverGoesBack() {
        val a = monotonicMs()
        val b = monotonicMs()
        assertTrue(b >= a)
    }
}
