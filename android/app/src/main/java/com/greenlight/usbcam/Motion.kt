package com.greenlight.usbcam

import kotlin.math.abs

class MotionDetector(private val sensitivity: Int) {
    private var last: IntArray? = null

    fun reset() { last = null }

    fun moving(grey: IntArray): Boolean {
        val before = last
        last = grey
        if (before == null || before.size != grey.size) return false
        return changedShare(before, grey) >= SHARES[sensitivity.coerceIn(SHARES.indices)]
    }

    companion object {
        private const val PIXEL_CHANGE = 24
        private val SHARES = doubleArrayOf(0.06, 0.02, 0.005)

        fun changedShare(before: IntArray, now: IntArray): Double {
            if (now.isEmpty()) return 0.0
            val shift = (now.average() - before.average()).toInt()
            return now.indices.count { abs(now[it] - before[it] - shift) > PIXEL_CHANGE }.toDouble() / now.size
        }
    }
}

class MotionRule(private val video: Boolean, private val gapMs: Long, private val armedAt: Long) {
    enum class Action { NONE, PHOTO, START_VIDEO, STOP_VIDEO }

    private var movedAt = 0L
    private var actedAt = Long.MIN_VALUE / 2
    var ownsVideo = false
        private set

    fun next(moving: Boolean, now: Long, busy: Boolean, recording: Boolean): Action {
        if (now - armedAt < SETTLE_MS) return Action.NONE
        if (moving) movedAt = now
        if (!video) {
            if (!moving || busy || now - actedAt < gapMs) return Action.NONE
            actedAt = now
            return Action.PHOTO
        }
        if (ownsVideo) {
            if (recording && now - movedAt >= gapMs) { ownsVideo = false; return Action.STOP_VIDEO }
            if (!recording && now - actedAt >= START_LIMIT_MS) ownsVideo = false
            return Action.NONE
        }
        if (!moving || busy || recording) return Action.NONE
        ownsVideo = true
        actedAt = now
        return Action.START_VIDEO
    }

    companion object {
        const val SETTLE_MS = 2000L
        const val START_LIMIT_MS = 5000L
    }
}
