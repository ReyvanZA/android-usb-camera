package com.greenlight.usbcam.remote

import com.greenlight.usbcam.ptp.Choice
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

object Bracket {
    enum class By { SHUTTER, EV }

    private const val MANUAL = "M"

    fun method(mode: String?, isoAuto: Boolean, shutterOk: Boolean, evOk: Boolean): By? = when {
        mode == MANUAL && isoAuto -> if (evOk) By.EV else null
        mode == MANUAL -> if (shutterOk) By.SHUTTER else null
        mode == null -> if (shutterOk) By.SHUTTER else if (evOk) By.EV else null
        else -> if (evOk) By.EV else if (shutterOk) By.SHUTTER else null
    }

    fun unavailable(mode: String?, isoAuto: Boolean) = when {
        mode == MANUAL && isoAuto -> "bracketing in M needs a fixed ISO: with Auto ISO the camera cancels each shutter change"
        mode == MANUAL -> "bracketing in M needs a shutter speed the phone can change (not Bulb)"
        else -> "bracketing needs a shutter speed or exposure compensation the camera lets the phone change"
    }

    fun nearestShutter(choices: List<Choice>, seconds: Double): Choice? =
        choices.filter { (it.number ?: 0.0) > 0.0 }.minByOrNull { abs(ln(it.number!! / seconds)) }

    fun nearestEv(choices: List<Choice>, ev: Double): Choice? =
        choices.filter { it.number != null }.minByOrNull { abs(it.number!! - ev) }

    fun captureTimeoutMs(baseSeconds: Double?, stops: Double): Long =
        ((baseSeconds ?: 1.0) * 2.0.pow(stops.coerceAtLeast(0.0)) * 1000).toLong() + 6000
}
