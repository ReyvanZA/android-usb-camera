package com.greenlight.usbcam.remote

object KeepAwake {
    const val HOLD_MS = 2 * 3600_000L
    const val REFRESH_MS = 3600_000L

    const val NOTIFY_MIN_MS = 1000L

    fun needsRefresh(acquiredAt: Long, now: Long) = acquiredAt <= 0L || now - acquiredAt >= REFRESH_MS || now < acquiredAt

    fun shouldNotify(shown: String?, text: String, shownAt: Long, now: Long) =
        text != shown && (shown == null || now - shownAt >= NOTIFY_MIN_MS || now < shownAt)
}
