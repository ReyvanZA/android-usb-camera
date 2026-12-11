package com.greenlight.usbcam.remote

import com.greenlight.usbcam.ptp.Choice
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

object Bracket {
    fun nearestShutter(choices: List<Choice>, seconds: Double): Choice? =
        choices.filter { (it.number ?: 0.0) > 0.0 }.minByOrNull { abs(ln(it.number!! / seconds)) }

    fun nearestEv(choices: List<Choice>, ev: Double): Choice? =
        choices.filter { it.number != null }.minByOrNull { abs(it.number!! - ev) }

    fun captureTimeoutMs(baseSeconds: Double?, stops: Double): Long =
        ((baseSeconds ?: 1.0) * 2.0.pow(stops.coerceAtLeast(0.0)) * 1000).toLong() + 6000
}
