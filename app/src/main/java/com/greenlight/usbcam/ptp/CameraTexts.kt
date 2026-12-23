package com.greenlight.usbcam.ptp

import com.greenlight.usbcam.ExplainedException
import com.greenlight.usbcam.R
import com.greenlight.usbcam.Texts

object CameraTexts {
    private val WORDS = mapOf(
        "Auto" to R.string.label_auto, "Off" to R.string.label_off, "On" to R.string.label_on,
        "Manual" to R.string.label_manual, "One-push" to R.string.label_one_push, "Daylight" to R.string.label_daylight,
        "Fluorescent" to R.string.label_fluorescent, "Tungsten" to R.string.label_tungsten, "Flash" to R.string.flash,
        "Cloudy" to R.string.label_cloudy, "Shade" to R.string.label_shade, "Colour temp." to R.string.label_colour_temp,
        "Preset" to R.string.label_preset, "Underwater" to R.string.label_underwater, "Auto (keep warm)" to R.string.label_auto_warm,
        "Auto (white)" to R.string.label_auto_white, "Natural light auto" to R.string.label_auto_natural,
        "Creative" to R.string.label_creative, "Action" to R.string.label_action, "Portrait" to R.string.label_portrait,
        "Landscape" to R.string.label_landscape, "Close-up" to R.string.label_close_up, "Sports" to R.string.label_sports,
        "Night portrait" to R.string.label_night_portrait, "Flash off" to R.string.label_flash_off, "Child" to R.string.label_child,
        "Scene" to R.string.label_scene, "Effects" to R.string.label_effects, "Fill (always)" to R.string.label_fill,
        "Red-eye auto" to R.string.label_red_eye_auto, "Red-eye fill" to R.string.label_red_eye_fill,
        "External sync" to R.string.label_external_sync, "Slow sync" to R.string.label_slow_sync,
        "Rear-curtain sync" to R.string.label_rear_sync, "Macro" to R.string.label_macro, "Bulb" to R.string.bulb,
        "Time" to R.string.label_time, "Composite" to R.string.label_composite, "ISO Auto" to R.string.label_iso_auto,
        "ISO Low" to R.string.label_iso_low, "Custom" to R.string.label_custom, "Lock" to R.string.label_lock,
        "Movie" to R.string.label_movie, "One-shot" to R.string.label_one_shot, "AI Servo" to R.string.label_ai_servo,
        "AI Focus" to R.string.label_ai_focus, "Pano" to R.string.label_panorama,
    )
    private val NUMBERED = mapOf(
        "Fluorescent" to R.string.label_fluorescent, "Custom" to R.string.label_custom, "Movie" to R.string.label_movie,
        "Mode" to R.string.setting_mode, "Focus" to R.string.focus, "Flash" to R.string.flash, "Flash mode" to R.string.label_flash_mode,
    )
    private val NUMBERED_LABEL = Regex("(${NUMBERED.keys.joinToString("|")}) ([0-9A-Z]+)")

    fun knows(label: String) = label in WORDS || NUMBERED_LABEL.matches(label)

    fun label(texts: Texts, label: String): String {
        WORDS[label]?.let { return texts.get(it) }
        val (word, number) = NUMBERED_LABEL.matchEntire(label)?.destructured ?: return label
        return texts.get(NUMBERED.getValue(word)) + " " + number
    }

    fun reason(texts: Texts, t: Throwable): String = when {
        t is PtpException -> answer(texts, t)
        t is ExplainedException -> texts.get(t.text, *t.args.map { arg(texts, it) }.toTypedArray())
        t is UnsupportedOperationException -> texts.get(R.string.err_unsupported)
        else -> t.message ?: t.javaClass.simpleName
    }

    private fun arg(texts: Texts, arg: Any): Any = when (arg) {
        is SettingKey -> texts.get(arg.text)
        is Choice -> label(texts, arg.label)
        is Unknown -> texts.get(R.string.unknown_value)
        else -> arg
    }

    private fun answer(texts: Texts, e: PtpException): String {
        val plain = when (e.code) {
            Ptp.RC_DeviceBusy -> R.string.err_busy
            Ptp.RC_OperationNotSupported -> R.string.err_unsupported
            Ptp.RC_InvalidDevicePropValue -> R.string.err_value_refused
            Ptp.RC_AccessDenied -> R.string.err_denied
            Ptp.RC_StoreNotAvailable -> R.string.err_card
            Ptp.RC_NikonOutOfFocus -> R.string.err_out_of_focus
            Ptp.RC_NikonWrongCameraMode -> R.string.err_wrong_mode
            Ptp.RC_NikonWrongCameraState, Ptp.RC_NikonInvalidStatus -> R.string.err_not_ready
            else -> null
        }
        if (plain != null) return texts.get(plain)
        val named = when (e.code) {
            Ptp.RC_GeneralError -> R.string.ptp_general_error
            Ptp.RC_SessionNotOpen -> R.string.ptp_session_not_open
            Ptp.RC_NikonHardwareError -> R.string.ptp_hardware_error
            Ptp.RC_NikonChangeModeFailed -> R.string.ptp_mode_change_failed
            Ptp.RC_NikonSetPropertyNotSupported -> R.string.ptp_setting_not_supported
            else -> null
        }
        return texts.get(R.string.err_camera_answered, named?.let { texts.get(it) } ?: Ptp.responseName(e.code), "0x%04X".format(e.op))
    }

    object Unknown
}
