package com.greenlight.usbcam.remote

object KeepAwake {
    const val HOLD_MS = 2 * 3600_000L
    const val REFRESH_MS = 3600_000L

    fun needsRefresh(acquiredAt: Long, now: Long) = acquiredAt <= 0L || now - acquiredAt >= REFRESH_MS || now < acquiredAt
}
