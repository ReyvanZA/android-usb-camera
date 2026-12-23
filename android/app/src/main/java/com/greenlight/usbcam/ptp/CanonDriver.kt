package com.greenlight.usbcam.ptp

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow

class CanonDriver(ptp: PtpConnection, info: DeviceInfo) : CameraDriver(ptp, info) {
    override val family = "Canon EOS"

    override val canLiveView get() = info.supports(OC_GetViewFinderData)
    override val canFocus get() = info.supports(OC_DoAf)
    override val canBulb get() = info.supports(OC_RemoteReleaseOn) || info.supports(OC_BulbStart)
    override val canMovie get() = canLiveView

    private val current = mutableMapOf<Int, Long>()
    private val allowed = mutableMapOf<Int, List<Long>>()
    private val pending = mutableListOf<NewObject>()
    private var evfBefore: Long? = null

    private val codes = linkedMapOf(
        SettingKey.MODE to DPC_AutoExposureMode,
        SettingKey.SHUTTER to DPC_ShutterSpeed,
        SettingKey.APERTURE to DPC_Aperture,
        SettingKey.ISO to DPC_ISOSpeed,
        SettingKey.EV to DPC_ExpCompensation,
        SettingKey.WB to DPC_WhiteBalance,
        SettingKey.FOCUS to DPC_FocusMode,
    )

    override fun start() {
        ptp.transact(OC_SetRemoteMode, 1, check = false)
        ptp.transact(OC_SetEventMode, 1, check = false)

        if (info.supports(OC_RequestDevicePropValue)) {
            (codes.values + listOf(DPC_AEModeDial, DPC_AvailableShots, DPC_EVFOutputDevice))
                .forEach { ptp.transact(OC_RequestDevicePropValue, it, check = false) }
        }

        repeat(3) { readEvents() }
    }

    override fun stop() {
        if (evfBefore != null) safe { liveViewStop() }
        safe { ptp.transact(OC_SetEventMode, 0, check = false) }
        safe { ptp.transact(OC_SetRemoteMode, 0, check = false) }
    }

    override fun poll(): List<NewObject> {
        readEvents()
        return pending.toList().also { pending.clear() }
    }

    private fun readEvents() {
        val events = CanonEvents.parse(ptp.transact(OC_GetEvent, check = false).data)
        current.putAll(events.values)
        allowed.putAll(events.lists)
        pending += events.objects
        if (events.values.isNotEmpty() || events.lists.isNotEmpty()) rebuild()
    }

    private fun rebuild() {
        val mode = current[DPC_AEModeDial] ?: current[DPC_AutoExposureMode]
        for ((key, code) in codes) {
            val cur = if (key == SettingKey.MODE) mode else current[code]
            val list = allowed[code].orEmpty()
            if (cur == null && list.isEmpty()) continue
            settings[key] = Setting(key, cur?.let { choice(key, it) }, list.map { choice(key, it) }, list.size > 1)
        }
        current[DPC_AvailableShots]?.let { shotsLeft = it.toInt() }
    }

    private fun setProp(code: Int, value: Long) {
        val b = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putInt(12).putInt(code).putInt(value.toInt())
        retryBusy { ptp.transact(OC_SetDevicePropValueEx, dataOut = b.array()) }
    }

    override fun set(key: SettingKey, choice: Choice) {
        val code = if (key == SettingKey.MODE && DPC_AEModeDial in allowed) DPC_AEModeDial else codes[key] ?: return
        setProp(code, choice.raw)
        Thread.sleep(80)
        readEvents()
    }

    private fun press() {
        try {
            retryBusy { ptp.transact(OC_RemoteReleaseOn, 3, 0) }
        } catch (t: Throwable) {
            safe { ptp.transact(OC_RemoteReleaseOff, 3, check = false) }
            throw t
        }
    }

    override fun capture() {
        if (info.supports(OC_RemoteReleaseOn)) {
            press()
            retryBusy { ptp.transact(OC_RemoteReleaseOff, 3) }
        } else {
            retryBusy { ptp.transact(OC_RemoteRelease) }
        }
    }

    override fun bulbStart() {
        if (info.supports(OC_RemoteReleaseOn)) press()
        else retryBusy { ptp.transact(OC_BulbStart) }
    }

    override fun bulbEnd() {
        if (info.supports(OC_RemoteReleaseOff)) retryBusy { ptp.transact(OC_RemoteReleaseOff, 3) }
        else retryBusy { ptp.transact(OC_BulbEnd) }
    }

    override fun liveViewStart() {
        readEvents()
        val before = current[DPC_EVFOutputDevice] ?: 1L
        if (DPC_EVFMode in current) safe { setProp(DPC_EVFMode, 1) }
        setProp(DPC_EVFOutputDevice, 2)
        evfBefore = before
    }

    override fun liveViewStop() {
        val before = evfBefore ?: return
        evfBefore = null
        setProp(DPC_EVFOutputDevice, evfRestore(before))
    }

    override fun liveViewFrame(): ByteArray? {
        val r = ptp.transact(OC_GetViewFinderData, 0x00100000, 0, 0, check = false)
        return if (r.ok) evfJpeg(r.data) else null
    }

    override fun autofocus() {
        retryBusy { ptp.transact(OC_DoAf) }
        Thread.sleep(1200)
        readEvents()
        if (info.supports(OC_AfCancel)) safe { ptp.transact(OC_AfCancel) }
    }

    override fun focusDrive(steps: Int) {
        val size = kotlin.math.abs(steps).coerceIn(1, 3)
        retryBusy { ptp.transact(OC_DriveLens, if (steps < 0) size else 0x8000 or size) }
    }

    override fun movieStart() = setProp(DPC_EVFRecordStatus, 4)
    override fun movieStop() = setProp(DPC_EVFRecordStatus, 0)

    companion object {
        const val OC_RemoteRelease = 0x910F
        const val OC_SetDevicePropValueEx = 0x9110
        const val OC_SetRemoteMode = 0x9114
        const val OC_SetEventMode = 0x9115
        const val OC_GetEvent = 0x9116
        const val OC_BulbStart = 0x9125
        const val OC_BulbEnd = 0x9126
        const val OC_RequestDevicePropValue = 0x9127
        const val OC_RemoteReleaseOn = 0x9128
        const val OC_RemoteReleaseOff = 0x9129
        const val OC_GetViewFinderData = 0x9153
        const val OC_DoAf = 0x9154
        const val OC_DriveLens = 0x9155
        const val OC_AfCancel = 0x9160

        const val EV_ObjectAddedEx = 0xC181
        const val EV_PropValueChanged = 0xC189
        const val EV_AvailListChanged = 0xC18A
        const val EV_ObjectAddedEx64 = 0xC1A7

        const val DPC_Aperture = 0xD101
        const val DPC_ShutterSpeed = 0xD102
        const val DPC_ISOSpeed = 0xD103
        const val DPC_ExpCompensation = 0xD104
        const val DPC_AutoExposureMode = 0xD105
        const val DPC_FocusMode = 0xD108
        const val DPC_WhiteBalance = 0xD109
        const val DPC_AvailableShots = 0xD11B
        const val DPC_AEModeDial = 0xD138
        const val DPC_EVFOutputDevice = 0xD1B0
        const val DPC_EVFMode = 0xD1B1
        const val DPC_EVFRecordStatus = 0xD1B8
        const val EVF_PC = 2L

        private val WB = mapOf(0 to "Auto", 1 to "Daylight", 2 to "Cloudy", 3 to "Tungsten", 4 to "Fluorescent",
            5 to "Flash", 6 to "Custom", 8 to "Shade", 9 to "Colour temp.", 10 to "PC-1", 11 to "PC-2", 12 to "PC-3",
            15 to "Custom 2", 16 to "Custom 3", 18 to "Custom 4", 19 to "Custom 5", 20 to "PC-4", 21 to "PC-5",
            23 to "Auto (white)")
        private val MODES = mapOf(0 to "P", 1 to "Tv", 2 to "Av", 3 to "M", 4 to "B", 5 to "A-DEP", 6 to "DEP",
            7 to "C1", 8 to "Lock", 9 to "Auto", 10 to "Night portrait", 11 to "Sports", 12 to "Portrait",
            13 to "Landscape", 14 to "Close-up", 15 to "Flash off", 16 to "C2", 17 to "C3", 19 to "CA",
            20 to "Movie", 22 to "A+", 25 to "SCN", 55 to "Fv")
        private val FOCUS = mapOf(0 to "One-shot", 1 to "AI Servo", 2 to "AI Focus", 3 to "MF")

        fun evfJpeg(data: ByteArray): ByteArray? {
            if (data.size < 8) return null
            val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            var off = 0
            while (off + 8 <= data.size) {
                val size = b.getInt(off); val type = b.getInt(off + 4)
                if (size < 8 || size > data.size - off) break
                if (type == 1 || type == 11) return data.copyOfRange(off + 8, off + size)
                off += size
            }
            return extractJpeg(data)
        }

        fun evfRestore(before: Long): Long =
            if (before and EVF_PC == 0L) before else (before and EVF_PC.inv()).takeIf { it != 0L } ?: 1L

        fun stops(v: Int): Double {
            val whole = Math.floorDiv(v, 8)
            val frac = when (Math.floorMod(v, 8)) { 0 -> 0.0; 3 -> 1 / 3.0; 4 -> 0.5; 5 -> 2 / 3.0; else -> Math.floorMod(v, 8) / 8.0 }
            return whole + frac
        }

        fun choice(key: SettingKey, raw: Long): Choice {
            val v = raw.toInt()
            return when (key) {
                SettingKey.SHUTTER -> when (v) {
                    0x0C -> Choice(raw, "Bulb")
                    0, 4 -> Choice(raw, "Auto")
                    else -> 2.0.pow(-stops(v - 0x38)).let { Choice(raw, Labels.shutter(it), it) }
                }
                SettingKey.APERTURE -> if (v == 0 || v == 0xFF || v == -1) Choice(raw, "f/--")
                    else 2.0.pow(stops(v - 8) / 2).let { Choice(raw, Labels.aperture(it), Labels.nominalAperture(it)) }
                SettingKey.ISO -> if (v == 0) Choice(raw, "ISO Auto")
                    else (100 * 2.0.pow(stops(v - 0x48))).let { Choice(raw, Labels.iso(it), Labels.nominalIso(it).toDouble()) }
                SettingKey.ISO_AUTO -> Choice(raw, Labels.onOff(raw))
                SettingKey.EV -> stops((v and 0xFF).toByte().toInt()).let { Choice(raw, Labels.ev(it), it) }
                SettingKey.WB -> Choice(raw, WB[v] ?: "WB $v")
                SettingKey.MODE -> Choice(raw, MODES[v] ?: "Mode $v")
                SettingKey.FOCUS -> Choice(raw, FOCUS[v] ?: "Focus $v")
                SettingKey.FLASH -> Choice(raw, "Flash $v")
            }
        }
    }
}
