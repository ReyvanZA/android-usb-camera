package com.greenlight.usbcam.remote

import androidx.annotation.StringRes
import com.greenlight.usbcam.R

object Transfer {
    const val OFF = 0
    const val JPEG = 1
    const val ALL = 2

    private val MOVIE_FORMATS = setOf(0x3008, 0x3009, 0x300A, 0x300B, 0x300C, 0x300D, 0xB982, 0xB984)
    private val MOVIE_TYPES = setOf("mov", "mp4", "m4v", "avi", "mts", "m2ts", "mpg", "mpeg", "mxf", "3gp", "wav", "mp3", "m4a", "lrv", "thm")

    fun parse(value: String?, legacyCopyJpegs: Boolean): Int = when (value) {
        "all" -> ALL
        "jpeg" -> JPEG
        "off" -> OFF
        else -> if (legacyCopyJpegs) JPEG else OFF
    }

    fun key(mode: Int) = when (mode) { ALL -> "all"; JPEG -> "jpeg"; else -> "off" }

    @StringRes
    fun label(mode: Int) = when (mode) {
        ALL -> R.string.transfer_all
        JPEG -> R.string.transfer_jpeg
        else -> R.string.transfer_off
    }

    fun next(mode: Int) = (mode + 1) % 3

    fun wants(mode: Int, isJpeg: Boolean) = mode == ALL || (mode == JPEG && isJpeg)

    fun isStill(name: String?, format: Int?): Boolean {
        if (format != null && format in MOVIE_FORMATS) return false
        val type = name?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return type !in MOVIE_TYPES
    }

    fun fits(size: Long?, maxHeap: Long) = size == null || size <= maxHeap / 3

    fun megabytes(size: Long) = (size + (1L shl 19)) shr 20

    fun fileName(reported: String?, fallback: String): String {
        val last = reported.orEmpty().replace('\\', '/').substringAfterLast('/')
        val clean = last.filter { it >= ' ' && it.code != 127 && it !in "\"*:<>?|" }.trim().trimStart('.').take(120)
        return clean.ifEmpty { fallback }
    }
}
