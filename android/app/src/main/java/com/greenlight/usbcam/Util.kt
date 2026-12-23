package com.greenlight.usbcam

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.View
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import java.io.File
import java.io.IOException
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val TAG = "UsbCam"

inline fun safe(what: String, block: () -> Unit) {
    try { block() } catch (t: Throwable) { Log.w(TAG, "$what failed", t) }
}

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun percent(value: Int): String = NumberFormat.getPercentInstance().format(value / 100.0)

fun BottomSheetDialog.showInFull() {
    behavior.skipCollapsed = true
    behavior.state = BottomSheetBehavior.STATE_EXPANDED
    show()
}

fun ChipGroup.addPreset(@StringRes name: Int, onTap: () -> Unit) {
    addView(Chip(context).apply {
        setText(name)
        setOnClickListener { onTap() }
    })
}

fun padForSystemBars(view: View, extra: Int = 0, consume: Boolean = false) {
    ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        v.updatePadding(bars.left + extra, bars.top + extra, bars.right + extra, bars.bottom + extra)
        if (consume) WindowInsetsCompat.CONSUMED else insets
    }
    ViewCompat.requestApplyInsets(view)
}

fun userMessage(t: Throwable, texts: Texts): String {
    val text = generateSequence(t) { it.cause }.mapNotNull { it.message }.joinToString(" ")
    return when {
        text.contains("ENOSPC", true) || text.contains("No space", true) -> texts.get(R.string.err_storage_full)
        t is SecurityException -> texts.get(R.string.err_save_denied)
        t is ExplainedException -> texts.get(t.text, *t.args)
        t is IOException -> texts.get(R.string.err_write)
        else -> t.message?.takeIf { it.isNotBlank() } ?: texts.get(R.string.err_unexpected, t.javaClass.simpleName)
    }
}

object MediaFiles {
    const val PHOTO_DIR = "Pictures/USB Cam"
    const val VIDEO_DIR = "Movies/USB Cam"
    const val RAW_DIR = "Download/USB Cam"

    fun stamp(): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    fun photoValues() = values("USBCam_${stamp()}.jpg", "image/jpeg", PHOTO_DIR)
    fun videoValues(stamp: String = stamp(), suffix: String = "") = values("USBCam_$stamp$suffix.mp4", "video/mp4", VIDEO_DIR)

    @Suppress("DEPRECATION")
    fun values(name: String, mime: String, dir: String) = ContentValues().apply {
        put(MediaStore.MediaColumns.MIME_TYPE, mime)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.RELATIVE_PATH, dir)
        } else {
            val file = legacyFile(dir, name)
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.DATA, file.absolutePath)
        }
    }

    @Suppress("DEPRECATION")
    fun legacyFile(dir: String, name: String): File {
        val folder = File(Environment.getExternalStorageDirectory(), dir)
        safe("create $dir") { folder.mkdirs() }
        return File(folder, freeName(name) { File(folder, it).exists() })
    }

    fun freeName(name: String, taken: (String) -> Boolean): String {
        if (!taken(name)) return name
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        for (n in 1..999) "$stem ($n)$ext".let { if (!taken(it)) return it }
        return "$stem (${System.currentTimeMillis()})$ext"
    }
}
