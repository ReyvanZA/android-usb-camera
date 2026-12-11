package com.greenlight.usbcam.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepAwakeTest {
    @Test fun refreshesBeforeTheHoldRunsOut() {
        assertTrue(KeepAwake.REFRESH_MS < KeepAwake.HOLD_MS)
    }

    @Test fun firstAcquireIsNeeded() {
        assertTrue(KeepAwake.needsRefresh(0L, 1000L))
    }

    @Test fun noRefreshWithinTheWindow() {
        assertFalse(KeepAwake.needsRefresh(1000L, 1000L + KeepAwake.REFRESH_MS - 1))
    }

    @Test fun refreshAfterTheWindow() {
        assertTrue(KeepAwake.needsRefresh(1000L, 1000L + KeepAwake.REFRESH_MS))
    }

    @Test fun clockGoingBackwardsRefreshes() {
        assertTrue(KeepAwake.needsRefresh(5000L, 1000L))
    }

    @Test fun aWeekLongTimeLapseStaysAwake() {
        var at = 0L
        var now = 1L
        val end = 7 * 24 * 3600_000L
        while (now < end) {
            if (KeepAwake.needsRefresh(at, now)) at = now
            assertTrue("lock lapsed at $now", now - at < KeepAwake.HOLD_MS)
            now += 250
        }
    }
}
