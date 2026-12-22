package com.greenlight.usbcam.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferTest {
    @Test fun parsesStoredValues() {
        assertEquals(Transfer.ALL, Transfer.parse("all", false))
        assertEquals(Transfer.JPEG, Transfer.parse("jpeg", false))
        assertEquals(Transfer.OFF, Transfer.parse("off", true))
    }

    @Test fun oldCopyJpegsSwitchIsKept() {
        assertEquals(Transfer.JPEG, Transfer.parse(null, true))
        assertEquals(Transfer.OFF, Transfer.parse(null, false))
    }

    @Test fun cyclesThroughAllModes() {
        assertEquals(Transfer.JPEG, Transfer.next(Transfer.OFF))
        assertEquals(Transfer.ALL, Transfer.next(Transfer.JPEG))
        assertEquals(Transfer.OFF, Transfer.next(Transfer.ALL))
    }

    @Test fun decidesWhichFilesMove() {
        assertFalse(Transfer.wants(Transfer.OFF, true))
        assertTrue(Transfer.wants(Transfer.JPEG, true))
        assertFalse(Transfer.wants(Transfer.JPEG, false))
        assertTrue(Transfer.wants(Transfer.ALL, false))
    }

    @Test fun cameraFileNamesCannotLeaveTheFolder() {
        assertEquals("x.apk", Transfer.fileName("../../DCIM/Camera/x.apk", "f.raw"))
        assertEquals("evil.nef", Transfer.fileName("D:\\photos\\evil.nef", "f.raw"))
        assertEquals("DSC_0001.NEF", Transfer.fileName("DSC_0001.NEF", "f.raw"))
        assertEquals("f.raw", Transfer.fileName("..", "f.raw"))
        assertEquals("f.raw", Transfer.fileName("dir/", "f.raw"))
        assertEquals("f.raw", Transfer.fileName(null, "f.raw"))
        assertEquals("f.raw", Transfer.fileName("  ", "f.raw"))
        assertEquals("hidden", Transfer.fileName("...hidden", "f.raw"))
        assertEquals("ab.jpg", Transfer.fileName("a\u0000b\n.jpg", "f.raw"))
        assertEquals(120, Transfer.fileName("x".repeat(300), "f.raw").length)
    }

    @Test fun moviesAreNotCopiedAsRaw() {
        assertTrue(Transfer.isStill("IMG_0001.CR2", null))
        assertTrue(Transfer.isStill("DSC_0001.NEF", 0x3000))
        assertTrue(Transfer.isStill(null, null))
        assertFalse(Transfer.isStill("MVI_0001.MP4", null))
        assertFalse(Transfer.isStill("MVI_0001.mov", 0x3000))
        assertFalse(Transfer.isStill("CLIP", 0x300D))
        assertFalse(Transfer.isStill(null, 0xB982))
    }

    @Test fun filesMustFitInMemory() {
        val heap = 256L shl 20
        assertTrue(Transfer.fits(null, heap))
        assertTrue(Transfer.fits(60L shl 20, heap))
        assertFalse(Transfer.fits(600L shl 20, heap))
        assertFalse(Transfer.fits(0xFFFFFFFFL, heap))
        assertEquals("600 MB", Transfer.megabytes(600L shl 20))
    }

    @Test fun keysRoundTrip() {
        for (m in listOf(Transfer.OFF, Transfer.JPEG, Transfer.ALL)) assertEquals(m, Transfer.parse(Transfer.key(m), false))
    }
}
