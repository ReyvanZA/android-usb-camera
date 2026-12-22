package com.greenlight.usbcam.ptp

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

class SonyStepper(
    private val step: (Int) -> Unit,
    private val read: () -> Double?,
    private val sleep: (Long) -> Unit = { Thread.sleep(it) },
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    enum class Result { REACHED, NEAREST, STUCK, UNKNOWN }

    var stepsSent = 0; private set

    fun moveTo(target: Double, tolerance: Double = 0.5): Result {
        var current = read() ?: return Result.UNKNOWN
        var direction = 1
        var reversed = false
        var jump = true
        repeat(MAX_COMMANDS) {
            val before = target - current
            if (abs(before) <= tolerance) return Result.REACHED
            val count = if (jump) abs(before).roundToInt().coerceIn(1, MAX_JUMP) else 1
            jump = false
            step(direction * sign(before).toInt() * count)
            stepsSent += count
            val settled = settle(current) ?: return Result.UNKNOWN
            if (settled == current) return Result.STUCK
            val after = target - settled
            current = settled
            when {
                abs(after) <= tolerance -> return Result.REACHED
                sign(after) != sign(before) -> if (count == 1) return Result.NEAREST
                abs(after) > abs(before) -> {
                    if (reversed) return Result.STUCK
                    reversed = true
                    direction = -direction
                }
            }
        }
        return Result.STUCK
    }

    private fun settle(from: Double): Double? {
        var until = now() + CHANGE_WAIT_MS
        var last = from
        var changed = false
        while (true) {
            sleep(POLL_MS)
            val v = read() ?: return null
            if (changed && v == last) return v
            if (v != last) { changed = true; last = v; until = now() + CHANGE_WAIT_MS }
            if (now() >= until) return last
        }
    }

    companion object {
        const val MAX_COMMANDS = 120
        const val MAX_JUMP = 100
        const val POLL_MS = 200L
        const val CHANGE_WAIT_MS = 3000L

        fun stepByte(count: Int): Byte = count.coerceIn(-MAX_JUMP, MAX_JUMP).toByte()
    }
}
