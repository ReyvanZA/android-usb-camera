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

    @Test fun keysRoundTrip() {
        for (m in listOf(Transfer.OFF, Transfer.JPEG, Transfer.ALL)) assertEquals(m, Transfer.parse(Transfer.key(m), false))
    }
}
