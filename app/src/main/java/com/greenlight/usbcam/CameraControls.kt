/*
 * USB Cam - Android app for UVC USB cameras
 * Copyright (C) 2026 ReyvanZA
 * Based on USB Cam by ReyvanZA - https://github.com/ReyvanZA/android-usb-camera
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Licensed under the GNU GPL v3 or later, with an additional attribution term
 * (GPL section 7(b)). See the LICENSE and NOTICE files.
 */

package com.greenlight.usbcam

import android.content.SharedPreferences
import com.serenegiant.usb.UVCControl

/** One adjustable camera value. */
class SliderControl(
    val key: String, val label: String, val min: Int, val max: Int,
    val get: () -> Int, val set: (Int) -> Unit, val reset: () -> Unit,
) {
    fun percent(v: Int = get()) = ((v - min) * 100f / (max - min)).toInt()
}

class ToggleControl(
    val key: String, val label: String,
    val get: () -> Boolean, val set: (Boolean) -> Unit, val reset: () -> Unit,
)

/**
 * The image controls the connected camera supports, plus saving them per camera so they come back
 * after the app or camera restarts (cameras forget them when unplugged).
 */
class CameraControls(private val ctrl: UVCControl, private val sp: SharedPreferences, deviceId: String) {

    private val prefix = "uvc_${deviceId}_"
    val toggles = mutableListOf<ToggleControl>()
    val sliders = mutableListOf<SliderControl>()
    var powerline: SliderControl? = null; private set

    init {
        toggle("ae", "Auto exposure", { ctrl.updateAutoExposureModeLimit() != null && ctrl.isAutoExposureModeEnable },
            { ctrl.isExposureTimeAuto }, { ctrl.setExposureTimeAuto(it) }, { ctrl.resetAutoExposureMode() })
        toggle("af", "Auto focus", { ctrl.updateFocusAutoLimit() != null && ctrl.isFocusAutoEnable },
            { ctrl.focusAuto }, { ctrl.setFocusAuto(it) }, { ctrl.resetFocusAuto() })
        toggle("awb", "Auto white balance", { ctrl.updateWhiteBalanceAutoLimit() != null && ctrl.isWhiteBalanceAutoEnable },
            { ctrl.whiteBalanceAuto }, { ctrl.setWhiteBalanceAuto(it) }, { ctrl.resetWhiteBalanceAuto() })

        slider("exposure", "Exposure", { ctrl.isExposureTimeAbsoluteEnable }, { ctrl.updateExposureTimeAbsoluteLimit() },
            { ctrl.exposureTimeAbsolute }, { ctrl.setExposureTimeAbsolute(it) }, { ctrl.resetExposureTimeAbsolute() })
        slider("focus", "Focus", { ctrl.isFocusAbsoluteEnable }, { ctrl.updateFocusAbsoluteLimit() },
            { ctrl.focusAbsolute }, { ctrl.setFocusAbsolute(it) }, { ctrl.resetFocusAbsolute() })
        slider("wb", "White balance", { ctrl.isWhiteBalanceEnable }, { ctrl.updateWhiteBalanceLimit() },
            { ctrl.whiteBalance }, { ctrl.setWhiteBalance(it) }, { ctrl.resetWhiteBalance() })
        slider("brightness", "Brightness", { ctrl.isBrightnessEnable }, { ctrl.updateBrightnessLimit() },
            { ctrl.brightness }, { ctrl.setBrightness(it) }, { ctrl.resetBrightness() })
        slider("contrast", "Contrast", { ctrl.isContrastEnable }, { ctrl.updateContrastLimit() },
            { ctrl.contrast }, { ctrl.setContrast(it) }, { ctrl.resetContrast() })
        slider("saturation", "Saturation", { ctrl.isSaturationEnable }, { ctrl.updateSaturationLimit() },
            { ctrl.saturation }, { ctrl.setSaturation(it) }, { ctrl.resetSaturation() })
        slider("sharpness", "Sharpness", { ctrl.isSharpnessEnable }, { ctrl.updateSharpnessLimit() },
            { ctrl.sharpness }, { ctrl.setSharpness(it) }, { ctrl.resetSharpness() })
        slider("gamma", "Gamma", { ctrl.isGammaEnable }, { ctrl.updateGammaLimit() },
            { ctrl.gamma }, { ctrl.setGamma(it) }, { ctrl.resetGamma() })
        slider("hue", "Hue", { ctrl.isHueEnable }, { ctrl.updateHueLimit() },
            { ctrl.hue }, { ctrl.setHue(it) }, { ctrl.resetHue() })
        slider("gain", "Gain", { ctrl.isGainEnable }, { ctrl.updateGainLimit() },
            { ctrl.gain }, { ctrl.setGain(it) }, { ctrl.resetGain() })
        slider("backlight", "Backlight compensation", { ctrl.isBacklightCompEnable }, { ctrl.updateBacklightCompLimit() },
            { ctrl.backlightComp }, { ctrl.setBacklightComp(it) }, { ctrl.resetBacklightComp() })
        slider("zoom_hw", "Camera zoom", { ctrl.isZoomAbsoluteEnable }, { ctrl.updateZoomAbsoluteLimit() },
            { ctrl.zoomAbsolute }, { ctrl.setZoomAbsolute(it) }, { ctrl.resetZoomAbsolute() })

        safe("anti-flicker") {
            if (ctrl.updatePowerlineFrequencyLimit() != null && ctrl.isPowerlineFrequencyEnable) {
                powerline = saved(SliderControl("powerline", "Anti-flicker", 0, 2,
                    { ctrl.powerlineFrequency }, { ctrl.powerlineFrequency = it }, { ctrl.resetPowerlineFrequency() }))
            }
        }
    }

    val isEmpty get() = toggles.isEmpty() && sliders.isEmpty() && powerline == null

    /** Put back everything the user changed on this camera. Auto switches first, then manual values. */
    fun restoreSaved() {
        toggles.forEach { t -> if (sp.contains(prefix + t.key)) safe("restore ${t.key}") { t.set(sp.getBoolean(prefix + t.key, true)) } }
        (sliders + listOfNotNull(powerline)).forEach { s ->
            if (sp.contains(prefix + s.key)) safe("restore ${s.key}") { s.set(sp.getInt(prefix + s.key, 0).coerceIn(s.min, s.max)) }
        }
    }

    fun resetAll() {
        toggles.forEach { safe("reset ${it.key}") { it.reset() } }
        (sliders + listOfNotNull(powerline)).forEach { safe("reset ${it.key}") { it.reset() } }
    }

    private fun toggle(key: String, label: String, supported: () -> Boolean,
                       get: () -> Boolean, set: (Boolean) -> Unit, reset: () -> Unit) = safe("camera control $key") {
        if (!supported()) return@safe
        toggles += ToggleControl(key, label, get,
            set = { v -> set(v); sp.edit().putBoolean(prefix + key, v).apply() },
            reset = { reset(); sp.edit().remove(prefix + key).apply() })
    }

    private fun slider(key: String, label: String, supported: () -> Boolean, limits: () -> IntArray?,
                       get: () -> Int, set: (Int) -> Unit, reset: () -> Unit) = safe("camera control $key") {
        val l = limits() ?: return@safe
        if (!supported() || l.size < 2 || l[1] <= l[0]) return@safe
        sliders += saved(SliderControl(key, label, l[0], l[1], get, set, reset))
    }

    /** Wraps a control so changes are saved and resets forget the saved value. */
    private fun saved(c: SliderControl) = SliderControl(c.key, c.label, c.min, c.max, c.get,
        set = { v -> c.set(v); sp.edit().putInt(prefix + c.key, v).apply() },
        reset = { c.reset(); sp.edit().remove(prefix + c.key).apply() })

}
