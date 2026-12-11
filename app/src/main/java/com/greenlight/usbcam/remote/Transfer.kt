package com.greenlight.usbcam.remote

object Transfer {
    const val OFF = 0
    const val JPEG = 1
    const val ALL = 2

    fun parse(value: String?, legacyCopyJpegs: Boolean): Int = when (value) {
        "all" -> ALL
        "jpeg" -> JPEG
        "off" -> OFF
        else -> if (legacyCopyJpegs) JPEG else OFF
    }

    fun key(mode: Int) = when (mode) { ALL -> "all"; JPEG -> "jpeg"; else -> "off" }

    fun label(mode: Int) = when (mode) {
        ALL -> "JPEG and RAW"
        JPEG -> "JPEG only"
        else -> "off (photos stay on the camera's card)"
    }

    fun next(mode: Int) = (mode + 1) % 3

    fun wants(mode: Int, isJpeg: Boolean) = mode == ALL || (mode == JPEG && isJpeg)
}
