package com.greenlight.usbcam.remote

import android.content.SharedPreferences
import androidx.core.content.edit
import com.greenlight.usbcam.R
import com.greenlight.usbcam.Texts
import com.greenlight.usbcam.ptp.Labels

data class Program(
    val delayS: Int = 0,
    val frames: Int = 1,
    val intervalS: Double = 0.0,
    val bulbS: Double = 0.0,
    val bracket: Int = 1,
    val bracketStepEv: Double = 1.0,
    val focusSteps: Int = 0,
    val focusSize: Int = 1,
) {
    val isSingle get() = delayS == 0 && frames == 1 && bulbS == 0.0 && bracket == 1
    val isLong get() = frames != 1 || delayS >= 30 || bulbS >= 30

    fun summary(texts: Texts): String {
        if (isSingle) return texts.get(R.string.summary_single)
        val parts = mutableListOf<String>()
        if (delayS > 0) parts += texts.get(R.string.summary_delay, Labels.seconds(delayS.toDouble()))
        if (frames != 1) parts += when {
            intervalS > 0 -> (if (frames == 0) "∞" else "$frames") + " × ${Labels.seconds(intervalS)}"
            frames == 0 -> "∞"
            else -> texts.count(R.plurals.shot_count, frames)
        }
        if (bulbS > 0) parts += texts.get(R.string.summary_bulb, Labels.seconds(bulbS))
        if (bracket > 1) parts += texts.get(R.string.summary_bracket, bracket, Labels.ev(bracketStepEv).removePrefix("+"))
        if (focusSteps > 0) parts += texts.get(R.string.summary_focus, focusSteps)
        return parts.joinToString(" · ")
    }

    fun save(sp: SharedPreferences) = sp.edit {
        putInt("rp_delay", delayS); putInt("rp_frames", frames); putFloat("rp_interval", intervalS.toFloat())
        putFloat("rp_bulb", bulbS.toFloat()); putInt("rp_bracket", bracket); putFloat("rp_step", bracketStepEv.toFloat())
        putInt("rp_focus", focusSteps); putInt("rp_focus_size", focusSize)
    }

    companion object {
        fun load(sp: SharedPreferences) = Program(
            sp.getInt("rp_delay", 0), sp.getInt("rp_frames", 1), sp.getFloat("rp_interval", 0f).toDouble(),
            sp.getFloat("rp_bulb", 0f).toDouble(), sp.getInt("rp_bracket", 1), sp.getFloat("rp_step", 1f).toDouble(),
            sp.getInt("rp_focus", 0), sp.getInt("rp_focus_size", 1),
        )

        fun number(typed: String): Double? = typed.trim().replace(',', '.').toDoubleOrNull()

        fun bracketOffsets(n: Int, step: Double): List<Double> =
            listOf(0.0) + (1..(n - 1) / 2).flatMap { listOf(-it * step, it * step) }
    }
}
