package com.greenlight.usbcam.ptp

import java.nio.ByteBuffer
import java.nio.ByteOrder
import android.util.Log
import com.greenlight.usbcam.TAG
import com.greenlight.usbcam.ExplainedException
import com.greenlight.usbcam.R
import kotlin.math.abs
import kotlin.math.log2

class SonyDriver(ptp: PtpConnection, info: DeviceInfo) : CameraDriver(ptp, info) {
    override val family = "Sony"
    override val canLiveView = true
    override val canFocus = true
    override val canBulb = true
    override val canMovie = true
    override val mustDownload = true

    private val descs = mutableMapOf<Int, PropDesc>()
    private val captured = CapturedSlot()
    private var v3 = false

    private val codes = linkedMapOf(
        SettingKey.MODE to Ptp.DPC_ExposureProgramMode,
        SettingKey.SHUTTER to DPC_ShutterSpeed,
        SettingKey.APERTURE to Ptp.DPC_FNumber,
        SettingKey.ISO to DPC_ISO,
        SettingKey.EV to Ptp.DPC_ExposureBiasCompensation,
        SettingKey.WB to Ptp.DPC_WhiteBalance,
        SettingKey.FOCUS to Ptp.DPC_FocusMode,
        SettingKey.FLASH to Ptp.DPC_FlashMode,
    )

    override fun start() {
        ptp.transact(OC_SDIOConnect, 1, 0, 0, check = false)
        ptp.transact(OC_SDIOConnect, 2, 0, 0, check = false)
        var ext = ptp.transact(OC_GetSDIOGetExtDeviceInfo, PROTOCOL_3, check = false)
        if (!ext.ok || ext.data.size < 2) ext = ptp.transact(OC_GetSDIOGetExtDeviceInfo, PROTOCOL_2, check = false)
        val version = protocolVersion(ext.data)
        v3 = version >= PROTOCOL_3
        Log.i(TAG, "Sony protocol version $version, direct settings ${if (v3) "yes" else "no"}")
        ptp.transact(OC_SDIOConnect, 3, 0, 0, check = false)
        Thread.sleep(300)
        readAll()
    }

    private fun readAll() {
        val data = ptp.transact(OC_GetAllExtDevicePropInfo, check = false).data
        if (data.size < 8) return
        val r = PtpReader(data, 8)
        while (r.remaining > 6) {
            val d = try { PropDesc.parse(r, sony = true, sonyV3 = v3) } catch (t: Throwable) { break }
            descs[d.code] = d
        }
        for ((key, code) in codes) {
            val d = descs[code] ?: continue
            var choices = d.allowed.map { choice(key, it) }
            if (choices.size < 2) choices = when (key) {
                SettingKey.SHUTTER -> SYNTHETIC_SHUTTER
                SettingKey.APERTURE -> SYNTHETIC_APERTURE
                else -> choices
            }
            settings[key] = Setting(key, choice(key, d.current), choices, d.writable)
        }
        descs[DPC_BatteryLevel]?.current?.toInt()?.let { if (it in 0..100) battery = "$it%" }
    }

    override fun poll(): List<NewObject> {
        readAll()
        val waiting = descs[DPC_ObjectInMemory]?.current ?: 0
        if (!captured.shouldOffer(waiting and 0x8000 != 0L)) return emptyList()
        val oi = objectInfo(HANDLE_CAPTURED) ?: return emptyList()
        captured.offered()
        return listOf(NewObject(HANDLE_CAPTURED, oi.filename, oi.isJpeg))
    }

    override fun set(key: SettingKey, choice: Choice) {
        val code = codes[key] ?: return
        val d = descs[code] ?: return
        if (matches(key, choice)) return
        if (v3 || d.allowed.contains(choice.raw)) {
            if (setDirect(code, d.type, key, choice)) return
        }
        if (!v3 && key == SettingKey.SHUTTER) {
            val direct = descs[DPC_ShutterSpeed2]
            if (direct != null && setDirect(DPC_ShutterSpeed2, direct.type, key, choice)) return
        }
        val target = position(key, choice) ?: return
        val stepper = SonyStepper(
            step = { n -> ptp.transact(OC_SetControlDeviceB, code, dataOut = byteArrayOf(SonyStepper.stepByte(n)), check = false) },
            read = { readAll(); settings[key]?.current?.let { position(key, it) } },
        )
        val result = stepper.moveTo(target)
        Log.i(TAG, "Sony $key to ${choice.label}: $result after ${stepper.stepsSent} step(s), now ${settings[key]?.current?.label}")
        if (result == SonyStepper.Result.STUCK || result == SonyStepper.Result.UNKNOWN)
            throw ExplainedException(R.string.err_not_moved, "the camera didn't move $key to ${choice.label} (it stayed at ${settings[key]?.current?.label})",
                key, choice, settings[key]?.current ?: CameraTexts.Unknown)
    }

    private fun matches(key: SettingKey, choice: Choice): Boolean {
        val now = settings[key]?.current ?: return false
        if (now.raw == choice.raw) return true
        val a = now.number; val b = choice.number
        return key == SettingKey.SHUTTER && a != null && b != null && abs(a - b) <= b * 0.02
    }

    private fun setDirect(code: Int, type: Int, key: SettingKey, choice: Choice): Boolean {
        ptp.transact(OC_SetControlDeviceA, code, dataOut = PropDesc.encode(type, choice.raw), check = false)
        repeat(DIRECT_CHECKS) {
            Thread.sleep(SonyStepper.POLL_MS)
            readAll()
            if (matches(key, choice)) return true
        }
        return false
    }

    private fun position(key: SettingKey, choice: Choice): Double? {
        if (key == SettingKey.ISO) {
            val list = descs[DPC_ISO]?.allowed.orEmpty()
            val i = list.indexOf(choice.raw)
            if (list.size > 1) return if (i >= 0) i.toDouble() else null
        }
        return position(key, choice.number, choice.isBulb)
    }

    private fun button(code: Int, value: Int) {
        ptp.transact(OC_SetControlDeviceB, code, dataOut = PropDesc.encode(Ptp.DT_UINT16, value.toLong()))
    }

    private fun press(holdMs: Long, settleMs: Long) {
        try {
            button(CTL_HalfPress, 2)
            Thread.sleep(holdMs)
            button(CTL_FullPress, 2)
            Thread.sleep(settleMs)
        } catch (t: Throwable) {
            safe { release() }
            throw t
        }
    }

    private fun release() {
        var failure: Throwable? = null
        for (code in listOf(CTL_FullPress, CTL_HalfPress)) {
            try { button(code, 1) } catch (t: Throwable) { failure = failure ?: t }
        }
        failure?.let { throw it }
    }

    override fun capture() {
        press(150, 200)
        release()
    }

    override fun bulbStart() = press(100, 0)
    override fun bulbEnd() = release()

    override fun autofocus() {
        try {
            button(CTL_HalfPress, 2)
            Thread.sleep(1200)
        } finally {
            button(CTL_HalfPress, 1)
        }
    }

    override fun focusDrive(steps: Int) {
        val amount = when (abs(steps)) { 1 -> 1; 2 -> 3; else -> 7 } * if (steps < 0) -1 else 1
        ptp.transact(OC_SetControlDeviceB, CTL_NearFar, dataOut = PropDesc.encode(Ptp.DT_INT16, amount.toLong()), check = false)
    }

    override fun movieStart() = button(CTL_MovieRec, 2)
    override fun movieStop() = button(CTL_MovieRec, 1)

    override fun liveViewFrame(): ByteArray? {
        val r = ptp.transact(Ptp.OC_GetObject, HANDLE_LIVEVIEW, check = false)
        return if (r.ok) liveJpeg(r.data) else null
    }

    override fun download(handle: Int): ByteArray {
        try {
            val data = ptp.transact(Ptp.OC_GetObject, handle, timeoutMs = 60_000, maxData = PtpConnection.downloadLimit()).data
            if (handle == HANDLE_CAPTURED) captured.downloaded()
            return data
        } catch (t: Throwable) {
            if (handle == HANDLE_CAPTURED) captured.failed()
            throw t
        }
    }

    class CapturedSlot(private val maxFailures: Int = 3) {
        private var offered = false
        private var failures = 0

        fun shouldOffer(inMemory: Boolean): Boolean {
            if (!inMemory) { offered = false; failures = 0 }
            return inMemory && !offered
        }

        fun offered() { offered = true }

        fun downloaded() { offered = false; failures = 0 }

        fun failed() { if (++failures < maxFailures) offered = false }
    }

    companion object {
        const val OC_SDIOConnect = 0x9201
        const val OC_GetSDIOGetExtDeviceInfo = 0x9202
        const val OC_SetControlDeviceA = 0x9205
        const val OC_SetControlDeviceB = 0x9207
        const val OC_GetAllExtDevicePropInfo = 0x9209

        const val PROTOCOL_2 = 0xC8
        const val PROTOCOL_3 = 0x12C
        private const val DIRECT_CHECKS = 6
        private const val BULB_SECONDS = 60.0

        const val DPC_ShutterSpeed = 0xD20D
        const val DPC_ShutterSpeed2 = 0xD229
        const val DPC_ObjectInMemory = 0xD215
        const val DPC_BatteryLevel = 0xD218
        const val DPC_ISO = 0xD21E
        const val CTL_HalfPress = 0xD2C1
        const val CTL_FullPress = 0xD2C2
        const val CTL_MovieRec = 0xD2C8
        const val CTL_NearFar = 0xD2D1

        const val HANDLE_CAPTURED = 0xFFFFC001.toInt()
        const val HANDLE_LIVEVIEW = 0xFFFFC002.toInt()

        fun liveJpeg(data: ByteArray): ByteArray? {
            if (data.size < 16) return null
            val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val off = b.getInt(0).toLong(); val len = b.getInt(4).toLong()
            if (off in 8 until data.size && len > 0 && off + len <= data.size) return data.copyOfRange(off.toInt(), (off + len).toInt())
            return extractJpeg(data)
        }

        fun protocolVersion(data: ByteArray): Int =
            if (data.size < 2) PROTOCOL_2 else (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8)

        fun writable(v3: Boolean, code: Int, getSet: Int, flag: Int): Boolean = when {
            v3 -> getSet == 1 && flag == 1
            getSet and 0x80 != 0 -> true
            flag == 1 -> true
            flag == 0 -> code == Ptp.DPC_FlashMode
            else -> code == Ptp.DPC_FocusMode || code == Ptp.DPC_ExposureMeteringMode
        }

        fun position(key: SettingKey, number: Double?, bulb: Boolean): Double? = when (key) {
            SettingKey.SHUTTER -> (if (bulb) BULB_SECONDS else number)?.takeIf { it > 0 }?.let { -3 * log2(it) }
            SettingKey.APERTURE -> number?.takeIf { it > 0 }?.let { 6 * log2(it) }
            SettingKey.ISO -> number?.takeIf { it > 0 }?.let { 3 * log2(it) }
            SettingKey.EV -> number?.let { it * 3 }
            else -> null
        }

        private val MODES = mapOf(1 to "M", 2 to "P", 3 to "A", 4 to "S", 0x8000 to "Auto", 0x8001 to "Auto+",
            0x8015 to "Pano", 0x8050 to "Movie P", 0x8051 to "Movie A", 0x8052 to "Movie S", 0x8053 to "Movie M",
            0x8040 to "MR1", 0x8041 to "MR2", 0x8042 to "MR3")
        private val FOCUS = mapOf(1 to "MF", 2 to "AF-S", 0x8004 to "AF-C", 0x8005 to "DMF", 0x8006 to "AF-A")

        private val SYNTHETIC_SHUTTER: List<Choice> = buildList {
            val slow = listOf(30, 25, 20, 15, 13, 10, 8, 6, 5, 4)
            slow.forEach { s -> add(Choice((s * 10L shl 16) or 10, Labels.shutter(s.toDouble()), s.toDouble())) }
            listOf(3.2, 2.5, 2.0, 1.6, 1.3, 1.0, 0.8, 0.6, 0.5, 0.4, 0.3).forEach { s ->
                add(Choice(((s * 10).toLong() shl 16) or 10, Labels.shutter(s), s))
            }
            listOf(4, 5, 6, 8, 10, 13, 15, 20, 25, 30, 40, 50, 60, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800,
                1000, 1250, 1600, 2000, 2500, 3200, 4000, 5000, 6400, 8000).forEach { d ->
                add(Choice((1L shl 16) or d.toLong(), "1/$d", 1.0 / d))
            }
            add(Choice(0, "Bulb"))
        }
        private val SYNTHETIC_APERTURE: List<Choice> = listOf(1.4, 1.6, 1.8, 2.0, 2.2, 2.5, 2.8, 3.2, 3.5, 4.0, 4.5, 5.0,
            5.6, 6.3, 7.1, 8.0, 9.0, 10.0, 11.0, 13.0, 14.0, 16.0, 18.0, 20.0, 22.0)
            .map { Choice((it * 100).toLong(), Labels.aperture(it), it) }

        fun choice(key: SettingKey, raw: Long): Choice = when (key) {
            SettingKey.SHUTTER -> if (raw == 0L) Choice(raw, "Bulb") else {
                val num = (raw ushr 16) and 0xFFFF; val den = raw and 0xFFFF
                if (den == 0L) Choice(raw, "?") else (num.toDouble() / den).let { Choice(raw, Labels.shutter(it), it) }
            }
            SettingKey.APERTURE -> if (raw == 0L) Choice(raw, "f/--") else (raw / 100.0).let { Choice(raw, Labels.aperture(it), it) }
            SettingKey.ISO -> (raw and 0xFFFFFF).let { if (it == 0xFFFFFFL || it == 0L) Choice(raw, "ISO Auto") else Choice(raw, "ISO $it", it.toDouble()) }
            SettingKey.ISO_AUTO -> Choice(raw, Labels.onOff(raw))
            SettingKey.EV -> (raw.toShort() / 1000.0).let { Choice(raw, Labels.ev(it), it) }
            SettingKey.WB -> Choice(raw, Labels.whiteBalance(raw))
            SettingKey.MODE -> Choice(raw, MODES[(raw and 0xFFFF).toInt()] ?: "Mode %X".format(raw))
            SettingKey.FOCUS -> Choice(raw, FOCUS[raw.toInt()] ?: Labels.focusMode(raw))
            SettingKey.FLASH -> Choice(raw, Labels.flashMode(raw))
        }
    }
}
