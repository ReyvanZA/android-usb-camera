package com.greenlight.usbcam.ptp

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object Labels {
    private val NOMINAL_FAST = listOf(4, 5, 6, 8, 10, 13, 15, 20, 25, 30, 40, 45, 50, 60, 80, 90, 100, 125, 160, 180, 200,
        250, 320, 350, 400, 500, 640, 750, 800, 1000, 1250, 1500, 1600, 2000, 2500, 3000, 3200, 4000, 5000, 6000, 6400,
        8000, 10000, 12800, 16000, 20000, 25600, 32000)
    private val NOMINAL_SLOW = listOf(0.3, 0.4, 0.5, 0.6, 0.7, 0.8, 1.0, 1.3, 1.5, 1.6, 2.0, 2.5, 3.0, 3.2, 4.0, 5.0, 6.0,
        8.0, 10.0, 13.0, 15.0, 20.0, 25.0, 30.0)
    private val NOMINAL_F = listOf(0.95, 1.0, 1.1, 1.2, 1.4, 1.6, 1.7, 1.8, 2.0, 2.2, 2.4, 2.5, 2.8, 3.2, 3.4, 3.5, 4.0, 4.5,
        4.8, 5.0, 5.6, 6.3, 6.7, 7.1, 8.0, 9.0, 9.5, 10.0, 11.0, 13.0, 14.0, 16.0, 18.0, 19.0, 20.0, 22.0, 25.0, 27.0,
        29.0, 32.0, 36.0, 38.0, 40.0, 45.0, 51.0, 54.0, 57.0, 64.0, 72.0, 76.0, 80.0, 91.0)
    private val NOMINAL_ISO = listOf(6, 8, 10, 12, 16, 20, 25, 32, 40, 50, 64, 80, 100, 125, 160, 200, 250, 320, 400,
        500, 640, 800, 1000, 1250, 1600, 2000, 2500, 3200, 4000, 5000, 6400, 8000, 10000, 12800, 16000, 20000, 25600,
        32000, 40000, 51200, 64000, 80000, 102400, 128000, 160000, 204800, 256000, 320000, 409600, 819200, 1638400, 3276800)

    private fun <T : Number> nearest(list: List<T>, v: Double): T =
        list.minBy { abs(ln(it.toDouble() / v)) }

    fun shutter(seconds: Double): String = when {
        seconds <= 0 -> "?"
        seconds < 0.29 -> "1/" + nearest(NOMINAL_FAST, 1 / seconds)
        seconds <= 45 -> {
            val n = nearest(NOMINAL_SLOW, seconds)
            if (n == n.roundToLong().toDouble()) "${n.roundToLong()}\"" else String.format(Locale.US, "%.1f\"", n)
        }
        else -> "${seconds.roundToLong()}\""
    }

    fun nominalAperture(f: Double): Double = nearest(NOMINAL_F, f)
    fun aperture(f: Double): String {
        if (f <= 0) return "?"
        val n = nominalAperture(f)
        return "f/" + if (n >= 10 || n == n.roundToLong().toDouble()) n.roundToLong().toString()
                      else String.format(Locale.US, "%.1f", n)
    }

    fun nominalIso(v: Double): Int = nearest(NOMINAL_ISO, v)
    fun iso(v: Double) = "ISO " + nominalIso(v)

    fun ev(ev: Double): String {
        if (abs(ev) < 0.05) return "0"
        val sign = if (ev < 0) "−" else "+"
        val a = abs(ev)
        var whole = a.toInt()
        val frac = a - whole
        val f = when {
            frac < 0.1 -> ""
            frac < 0.42 -> "⅓"
            frac < 0.58 -> "½"
            frac < 0.9 -> "⅔"
            else -> { whole += 1; "" }
        }
        return sign + (if (whole > 0) whole.toString() else "") + f.ifEmpty { if (whole == 0) "0" else "" }
    }

    fun seconds(s: Double): String = when {
        s < 60 -> if (s == s.roundToLong().toDouble()) "${s.roundToLong()} s" else String.format(Locale.US, "%.1f s", s)
        s < 3600 -> "%d:%02d".format((s / 60).toInt(), (s % 60).toInt())
        else -> "%d:%02d:%02d".format((s / 3600).toInt(), ((s % 3600) / 60).toInt(), (s % 60).toInt())
    }

    fun whiteBalance(v: Long): String = when (v.toInt()) {
        1 -> "Manual"; 2 -> "Auto"; 3 -> "One-push"; 4 -> "Daylight"; 5 -> "Fluorescent"; 6 -> "Tungsten"; 7 -> "Flash"
        0x8010 -> "Cloudy"; 0x8011 -> "Shade"; 0x8012 -> "Colour temp."; 0x8013 -> "Preset"
        0x8001 -> "Fluorescent 1"; 0x8002 -> "Fluorescent 2"; 0x8003 -> "Fluorescent 3"; 0x8004 -> "Fluorescent 4"
        0x8006 -> "Underwater"; 0x8020 -> "Custom 1"; 0x8021 -> "Custom 2"; 0x8022 -> "Custom 3"
        0x8016 -> "Auto (keep warm)"; 0x8017 -> "Natural light auto"
        else -> "WB %X".format(v)
    }

    fun program(v: Long): String = when (v.toInt()) {
        1 -> "M"; 2 -> "P"; 3 -> "A"; 4 -> "S"; 5 -> "Creative"; 6 -> "Action"; 7 -> "Portrait"
        0x8010 -> "Auto"; 0x8011 -> "Portrait"; 0x8012 -> "Landscape"; 0x8013 -> "Close-up"; 0x8014 -> "Sports"
        0x8015 -> "Night portrait"; 0x8016 -> "Flash off"; 0x8017 -> "Child"; 0x8018 -> "Scene"; 0x8019 -> "Effects"
        0x8050 -> "U1"; 0x8051 -> "U2"; 0x8052 -> "U3"
        else -> "Mode %X".format(v)
    }

    fun flashMode(v: Long): String = when (v.toInt()) {
        1 -> "Auto"; 2 -> "Off"; 3 -> "Fill (always)"; 4 -> "Red-eye auto"; 5 -> "Red-eye fill"; 6 -> "External sync"
        0x8010 -> "Slow sync"; 0x8011 -> "Rear-curtain sync"
        else -> "Flash mode %X".format(v)
    }

    fun onOff(v: Long): String = if (v == 0L) "Off" else "On"

    fun focusMode(v: Long): String = when (v.toInt()) {
        1 -> "MF"; 2 -> "AF"; 3 -> "Macro"; 0x8010 -> "AF-S"; 0x8011 -> "AF-C"; 0x8012 -> "AF-A"; 0x8013 -> "AF-F"
        else -> "Focus %X".format(v)
    }
}
