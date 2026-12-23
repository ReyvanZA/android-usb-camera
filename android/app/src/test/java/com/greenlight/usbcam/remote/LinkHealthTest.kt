package com.greenlight.usbcam.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkHealthTest {
    @Test fun givesUpAfterConsecutiveFailures() {
        val h = LinkHealth(3)
        assertFalse(h.failed())
        assertFalse(h.failed())
        assertTrue(h.failed())
    }

    @Test fun successResetsTheCount() {
        val h = LinkHealth(3)
        h.failed(); h.failed()
        h.ok()
        assertFalse(h.failed())
        assertFalse(h.failed())
        assertTrue(h.failed())
    }
}
