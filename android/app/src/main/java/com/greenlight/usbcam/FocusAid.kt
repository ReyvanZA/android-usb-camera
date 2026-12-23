package com.greenlight.usbcam

import kotlin.math.abs

object FocusAid {
    const val PEAK_COLOUR = 0xFFFF3D3D.toInt()
    const val ZEBRA_COLOUR = 0xD0000000.toInt()
    private const val STRIPE_BITS = 3

    private val PEAK_LIMITS = intArrayOf(Int.MAX_VALUE, 130, 85, 50)

    fun peakLimit(level: Int) = PEAK_LIMITS[level.coerceIn(PEAK_LIMITS.indices)]
    fun zebraLimit(percent: Int) = if (percent <= 0) Int.MAX_VALUE else percent * 255 / 100

    fun paint(grey: IntArray, w: Int, h: Int, peakLimit: Int, zebraLimit: Int, out: IntArray) {
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val inside = x > 0 && y > 0 && x < w - 1 && y < h - 1
            out[i] = when {
                inside && abs(grey[i + 1] - grey[i - 1]) + abs(grey[i + w] - grey[i - w]) > peakLimit -> PEAK_COLOUR
                grey[i] >= zebraLimit && (x + y shr STRIPE_BITS) and 1 == 0 -> ZEBRA_COLOUR
                else -> 0
            }
        }
    }
}
