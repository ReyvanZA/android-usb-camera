package com.greenlight.usbcam

import android.content.Context
import android.content.SharedPreferences
import android.hardware.usb.UsbDevice
import androidx.core.content.edit
import androidx.preference.PreferenceDataStore
import androidx.preference.PreferenceManager
import com.greenlight.usbcam.remote.Program
import com.serenegiant.usb.Size
import com.serenegiant.usb.UVCCamera

class Prefs(private val context: Context) {
    val sp: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)

    val keepScreenOn get() = sp.getBoolean("keep_screen_on", true)
    val showInfo get() = sp.getBoolean("show_info", true)
    val jpegQuality get() = sp.getInt("jpeg_quality", 95).coerceIn(50, 100)
    val recordAudio get() = sp.getBoolean("record_audio", false)
    val audioSampleRate get() = sp.getString("audio_sample_rate", "48000")!!.toIntOrNull() ?: 48000
    val audioChannels get() = sp.getString("audio_channels", "1")!!.toIntOrNull() ?: 1
    val mirror get() = sp.getBoolean("mirror", false)
    val burstShots get() = (sp.getString("burst", "3")!!.toIntOrNull() ?: 1).coerceIn(1, 5)
    val sharpenAmount get() = sp.getString("sharpen", "0")!!.toFloatOrNull() ?: 0f

    val videoBitrateMbps: Int? get() = sp.getString("video_bitrate", "auto")!!.toIntOrNull()

    val volumeKeys get() = sp.getString("volume_keys", ShutterKeys.PHOTO)!!
    val dateStamp get() = sp.getBoolean("date_stamp", false)
    val tagLocation get() = sp.getBoolean("tag_location", false)
    val pipOnLeave get() = sp.getBoolean("pip_on_leave", false)

    var grid: Int
        get() = sp.getInt("grid", AssistView.GRID_OFF)
        set(v) = sp.edit { putInt("grid", v) }
    var level: Boolean
        get() = sp.getBoolean("level", false)
        set(v) = sp.edit { putBoolean("level", v) }
    var peaking: Int
        get() = sp.getInt("peaking", 0)
        set(v) = sp.edit { putInt("peaking", v) }
    var zebra: Int
        get() = sp.getInt("zebra", 0)
        set(v) = sp.edit { putInt("zebra", v) }

    var series: Program
        get() = Program(delayS = sp.getInt("series_delay", 0), frames = sp.getInt("series_frames", 1), intervalS = sp.getFloat("series_interval", 0f).toDouble())
        set(v) = sp.edit { putInt("series_delay", v.delayS).putInt("series_frames", v.frames).putFloat("series_interval", v.intervalS.toFloat()) }

    var seriesVideo: Boolean
        get() = sp.getBoolean("series_video", false)
        set(v) = sp.edit { putBoolean("series_video", v) }

    var motionVideo: Boolean
        get() = sp.getBoolean("motion_video", false)
        set(v) = sp.edit { putBoolean("motion_video", v) }
    var motionSensitivity: Int
        get() = sp.getInt("motion_sensitivity", 1)
        set(v) = sp.edit { putInt("motion_sensitivity", v) }
    var motionGapS: Int
        get() = sp.getInt("motion_gap", 5)
        set(v) = sp.edit { putInt("motion_gap", v) }

    var fillScreen: Boolean
        get() = sp.getBoolean("fill_screen", true)
        set(v) = sp.edit { putBoolean("fill_screen", v) }
    var rotation: Int
        get() = sp.getInt("rotation", 0)
        set(v) = sp.edit { putInt("rotation", v) }
    val zoom get() = sp.getFloat("zoom", 1f)
    val panX get() = sp.getFloat("pan_x", 0f)
    val panY get() = sp.getFloat("pan_y", 0f)
    fun saveView(zoom: Float, panX: Float, panY: Float) =
        sp.edit { putFloat("zoom", zoom).putFloat("pan_x", panX).putFloat("pan_y", panY) }

    var activeCamera: String
        get() = sp.getString("active_camera", "")!!
        set(v) = sp.edit { putString("active_camera", v) }

    var resolution: String
        get() = sp.getString(resolutionKey, "auto")!!
        set(v) = sp.edit { putString(resolutionKey, v) }

    var fps: Int?
        get() = sp.getString(fpsKey, "max")!!.toIntOrNull()
        set(v) = sp.edit { putString(fpsKey, v?.toString() ?: "max") }

    val cameraName get() = sp.getString("name_$activeCamera", "")!!

    fun cameraReport(texts: Texts) = describeReport(sp.getString("camera_report", "")!!, texts)

    fun cameraSizes(): List<Size> =
        sp.getString("sizes_$activeCamera", "")!!.lines().mapNotNull(::parseSize)

    fun rememberCamera(device: UsbDevice, sizes: List<Size>) {
        val unique = sizes.distinctBy(::sizeKey).sortedWith(LARGEST_FIRST)
        val native = unique.firstOrNull()
        val name = device.productName ?: context.getString(R.string.usb_camera)
        sp.edit {
            putString("sizes_${deviceId(device)}", unique.joinToString("\n", transform = ::encodeSize))
            putString("name_${deviceId(device)}", name)
            putString("camera_report", listOf(name, device.manufacturerName.orEmpty(), deviceId(device),
                native?.let { "${it.width}×${it.height}" }.orEmpty(), unique.size.toString())
                .joinToString("\t") { it.replace('\t', ' ') })
        }
    }

    val cameraModeStore = object : PreferenceDataStore() {
        override fun getString(key: String, defValue: String?) = when (key) {
            "resolution" -> sp.getString(resolutionKey, defValue)
            "fps" -> sp.getString(fpsKey, defValue)
            else -> sp.getString(key, defValue)
        }
        override fun putString(key: String, value: String?) = sp.edit {
            putString(when (key) { "resolution" -> resolutionKey; "fps" -> fpsKey; else -> key }, value)
        }
    }

    private val resolutionKey get() = "res_$activeCamera"
    private val fpsKey get() = "fps_$activeCamera"

    companion object {
        val LARGEST_FIRST: Comparator<Size> = compareByDescending<Size> { it.width.toLong() * it.height }
            .thenByDescending { it.type == UVCCamera.UVC_VS_FRAME_MJPEG }
            .thenByDescending { fpsOf(it).max() }

        fun deviceId(d: UsbDevice) = "%04x:%04x".format(d.vendorId, d.productId)
        fun sizeKey(s: Size) = "${s.width}x${s.height}:${s.type}"
        fun fpsOf(s: Size): List<Int> = s.fpsList.orEmpty().ifEmpty { listOf(s.fps) }
        fun formatName(type: Int) = when (type) {
            UVCCamera.UVC_VS_FRAME_MJPEG -> "MJPEG"
            UVCCamera.UVC_VS_FRAME_UNCOMPRESSED -> "YUV"
            else -> "type $type"
        }
        fun sizeLabel(s: Size, texts: Texts) =
            texts.get(R.string.size_label, "${s.width} × ${s.height}", formatName(s.type), fpsOf(s).max())

        fun describeReport(saved: String, texts: Texts): String {
            val parts = saved.split("\t")
            if (parts.size != 5) return saved
            val (name, maker, id, largest, modes) = parts
            val camera = if (maker.isEmpty()) name else texts.get(R.string.report_by, name, maker)
            if (largest.isEmpty()) return "$camera ($id)"
            return "$camera ($id), ${texts.get(R.string.report_max, largest)}, ${texts.count(R.plurals.mode_count, modes.toIntOrNull() ?: 0)}"
        }

        fun encodeSize(s: Size) = "${sizeKey(s)}|${fpsOf(s).joinToString(",")}"

        fun pickMode(sizes: List<Size>, resolution: String, wantFps: Int?): Size? {
            val base = sizes.firstOrNull { sizeKey(it) == resolution } ?: sizes.minWithOrNull(LARGEST_FIRST) ?: return null
            return base.clone().apply {
                val rates = fpsOf(this)
                fps = if (wantFps == null) rates.max() else rates.filter { it <= wantFps }.maxOrNull() ?: rates.min()
            }
        }

        fun parseSize(line: String): Size? {
            val parts = line.split("|")
            val type = parts[0].substringAfter(":", "").toIntOrNull() ?: return null
            val wh = parts[0].substringBefore(":").split("x").mapNotNull { it.toIntOrNull() }
            if (wh.size != 2) return null
            val rates = parts.getOrNull(1)?.split(",")?.mapNotNull { it.toIntOrNull() }.orEmpty().ifEmpty { listOf(30) }
            return Size(type, wh[0], wh[1], rates.max(), rates)
        }
    }
}
