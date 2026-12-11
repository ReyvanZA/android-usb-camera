package com.greenlight.usbcam

import android.util.Log

object AppLog {
    const val MARKER = "---- log cleared ----"

    fun afterLastMarker(lines: List<String>): List<String> {
        val i = lines.indexOfLast { it.contains(MARKER) }
        return if (i < 0) lines else lines.drop(i + 1)
    }

    fun read(maxLines: Int = 1500): List<String> = try {
        val p = ProcessBuilder("logcat", "-d", "-v", "time", "-t", "8000", "UsbCam:V", "UVCCamera:W", "AndroidRuntime:E", "*:S")
            .redirectErrorStream(true).start()
        val lines = try { p.inputStream.bufferedReader().use { it.readLines() } } finally { p.destroy() }
        afterLastMarker(lines).filterNot { it.startsWith("---------") }.takeLast(maxLines)
    } catch (t: Throwable) {
        listOf("Couldn't read the log: ${t.message}")
    }

    fun clear() { Log.i(TAG, MARKER) }
}
