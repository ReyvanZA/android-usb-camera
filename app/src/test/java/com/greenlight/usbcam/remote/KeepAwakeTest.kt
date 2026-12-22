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

    @Test fun firstNotificationTextIsShown() {
        assertTrue(KeepAwake.shouldNotify(null, "Frame 1/10", 0L, 5L))
    }

    @Test fun sameTextIsNotPostedAgain() {
        assertFalse(KeepAwake.shouldNotify("Frame 1/10", "Frame 1/10", 0L, 60_000L))
    }

    @Test fun newTextWaitsForTheMinimumGap() {
        assertFalse(KeepAwake.shouldNotify("a", "b", 1000L, 1000L + KeepAwake.NOTIFY_MIN_MS - 1))
        assertTrue(KeepAwake.shouldNotify("a", "b", 1000L, 1000L + KeepAwake.NOTIFY_MIN_MS))
    }

    @Test fun aCountdownPostsAtMostOncePerSecond() {
        var shown: String? = null
        var at = 0L
        var posts = 0
        for (now in 0L until 60_000L step 250) {
            val text = "next in ${(60_000L - now + 999) / 1000} s"
            if (KeepAwake.shouldNotify(shown, text, at, now)) { shown = text; at = now; posts++ }
        }
        assertTrue("posted $posts times in a minute", posts <= 60)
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
