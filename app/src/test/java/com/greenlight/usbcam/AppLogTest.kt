package com.greenlight.usbcam

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLogTest {
    @Test fun keepsEverythingWithoutMarker() {
        assertEquals(listOf("a", "b"), AppLog.afterLastMarker(listOf("a", "b")))
    }

    @Test fun dropsLinesUpToLastMarker() {
        val lines = listOf("a", "I/UsbCam: ${AppLog.MARKER}", "b", "I/UsbCam: ${AppLog.MARKER}", "c")
        assertEquals(listOf("c"), AppLog.afterLastMarker(lines))
    }

    @Test fun markerAtEndLeavesNothing() {
        assertEquals(emptyList<String>(), AppLog.afterLastMarker(listOf("a", AppLog.MARKER)))
    }
}
