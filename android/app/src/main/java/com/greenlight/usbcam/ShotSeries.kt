package com.greenlight.usbcam

import com.greenlight.usbcam.remote.Program

class ShotSeries(val program: Program, startedAt: Long) {
    sealed interface Step {
        data object Shoot : Step
        data object Busy : Step
        data object Done : Step
        data class Wait(val seconds: Int) : Step
    }

    private val intervalMs = (program.intervalS * 1000).toLong()
    private var nextAt = startedAt + program.delayS * 1000L
    private var shooting = false
    private var failedInARow = 0

    var attempts = 0
        private set
    var saved = 0
        private set

    fun step(now: Long): Step = when {
        shooting -> Step.Busy
        failedInARow >= MAX_FAILURES || (program.frames > 0 && attempts >= program.frames) -> Step.Done
        now >= nextAt -> Step.Shoot
        else -> Step.Wait(((nextAt - now + 999) / 1000).toInt())
    }

    fun shotStarted(now: Long) {
        shooting = true
        attempts++
        nextAt = if (now - nextAt < intervalMs) nextAt + intervalMs else now + intervalMs
    }

    fun shotFinished(ok: Boolean) {
        shooting = false
        if (ok) { saved++; failedInARow = 0 } else failedInARow++
    }

    companion object {
        const val MAX_FAILURES = 3
    }
}
