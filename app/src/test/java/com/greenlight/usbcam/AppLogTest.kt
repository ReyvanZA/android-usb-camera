package com.greenlight.usbcam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test fun shortLogIsSharedWhole() {
        assertEquals("a\nb", AppLog.clip("a\nb"))
    }

    @Test fun longLogKeepsItsNewestWholeLines() {
        val text = (1..100).joinToString("\n") { "line $it" }
        val clipped = AppLog.clip(text, 40)
        assertTrue(clipped.startsWith("(earlier lines left out)\n"))
        assertTrue(clipped.endsWith("line 99\nline 100"))
        assertTrue(clipped.lines().drop(1).all { it.matches(Regex("line \\d+")) })
        assertTrue(clipped.length <= 40 + 30)
    }

    @Test fun sharedLogStaysUnderTheSystemLimit() {
        val clipped = AppLog.clip("x".repeat(3_000_000))
        assertTrue(clipped.length * 2 < 500_000)
    }
}
