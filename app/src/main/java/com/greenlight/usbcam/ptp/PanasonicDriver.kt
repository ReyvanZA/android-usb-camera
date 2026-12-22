package com.greenlight.usbcam.ptp

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class PanasonicDriver(ptp: PtpConnection, info: DeviceInfo) : StandardDriver(ptp, info) {
    override val family = "Panasonic"
    override val canLiveView = true
    override val canFocus = true
    override val canAutofocus = false
    override val canMovie = true
    override val propCodes = emptyMap<SettingKey, Int>()
    override val objectAddedEvents = setOf(Ptp.EC_ObjectAdded, EC_ObjectAdded, EC_ObjectAddedInMemory)

    private var logged = false
    private var live = false

    class Prop(val key: SettingKey, val list: Int, val param: Int, val size: Int, val currentFromParam: Boolean)
    class Listing(val current: Long, val values: List<Long>)

    override fun readSettings() {
        for (p in PROPS) {
            val block = ptp.transact(OC_ListProperty, p.list, 0, 0, check = false, quiet = logged)
            val listing = (if (block.ok) parseList(block.data, p.size) else null) ?: continue
            var current = listing.current
            if (p.currentFromParam || current == 0L) value(p.param)?.let { current = it }
            settings[p.key] = Setting(p.key, choice(p.key, current), listing.values.map { choice(p.key, it) }, true)
        }
        logged = true
    }

    private fun value(code: Int): Long? {
        val r = ptp.transact(OC_GetProperty, code, check = false, quiet = logged)
        return if (r.ok) parseValue(r.data) else null
    }

    override fun choice(key: SettingKey, raw: Long): Choice = decode(key, raw)

    override fun set(key: SettingKey, choice: Choice) {
        val p = PROPS.firstOrNull { it.key == key } ?: return
        retryBusy { ptp.transact(OC_SetProperty, p.param, dataOut = packValue(p.param, p.size, choice.raw)) }
        readAll()
    }

    override fun capture() {
        armCapture()
        retryBusy { ptp.transact(OC_Capture, CAPTURE_RELEASE) }
    }

    override fun liveViewStart() {
        retryBusy { ptp.transact(OC_LiveView, LIVE_START) }
        live = true
        Thread.sleep(100)
    }

    override fun liveViewStop() {
        if (!live) return
        live = false
        ptp.transact(OC_LiveView, LIVE_STOP, check = false)
    }

    override fun stop() {
        safe { liveViewStop() }
    }

    override fun liveViewFrame(): ByteArray? {
        val r = ptp.transact(OC_LiveViewImage, check = false, quiet = true)
        return if (r.ok) extractJpeg(r.data) else null
    }

    override fun focusDrive(steps: Int) {
        drive(driveMode(steps))
        Thread.sleep(120)
        safe { drive(DRIVE_STOP) }
    }

    private fun drive(mode: Int) {
        val b = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).putInt(DRIVE_CODE).putInt(2).putShort(mode.toShort())
        ptp.transact(OC_ManualFocusDrive, DRIVE_CODE, dataOut = b.array())
    }

    override fun movieStart() { retryBusy { ptp.transact(OC_MovieControl, MOVIE_START) } }
    override fun movieStop() { retryBusy { ptp.transact(OC_MovieControl, MOVIE_STOP) } }

    companion object {
        const val EXTENSION = 0x1CL
        const val OC_ListProperty = 0x9108
        const val OC_GetProperty = 0x9402
        const val OC_SetProperty = 0x9403
        const val OC_Capture = 0x9404
        const val OC_MovieControl = 0x940C
        const val OC_LiveView = 0x9412
        const val OC_ManualFocusDrive = 0x9416
        const val OC_LiveViewImage = 0x9706
        const val EC_ObjectAdded = 0xC108
        const val EC_ObjectAddedInMemory = 0xC109
        const val CAPTURE_RELEASE = 0x03000011
        const val LIVE_START = 0x0D000010
        const val LIVE_STOP = 0x0D000011
        const val MOVIE_START = 0x07000011
        const val MOVIE_STOP = 0x07000012
        const val DRIVE_CODE = 0x03010011
        const val DRIVE_STOP = 0
        const val DPC_ISO = 0x02000020

        val PROPS = listOf(
            Prop(SettingKey.SHUTTER, 0x02000030, 0x02000031, 4, false),
            Prop(SettingKey.APERTURE, 0x02000040, 0x02000041, 2, true),
            Prop(SettingKey.ISO, DPC_ISO, 0x02000021, 4, true),
            Prop(SettingKey.EV, 0x02000060, 0x02000061, 2, false),
        )

        fun probe(ptp: PtpConnection): Boolean = try {
            val r = ptp.transact(OC_ListProperty, DPC_ISO, 0, 0, check = false)
            r.ok && parseList(r.data, 4) != null
        } catch (t: Throwable) { false }

        fun driveMode(steps: Int): Int = when {
            steps <= -3 -> 4
            steps < 0 -> 3
            steps >= 3 -> 1
            else -> 2
        }

        private fun read(b: ByteBuffer, at: Int, size: Int): Long =
            if (size == 2) (b.getShort(at).toLong() and 0xFFFF) else (b.getInt(at).toLong() and 0xFFFFFFFFL)

        fun parseList(data: ByteArray, size: Int): Listing? {
            if (data.size < 28 || (size != 2 && size != 4)) return null
            val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val header = b.getInt(4).toLong() and 0xFFFFFFFFL
            if (header > data.size) return null
            val base = header.toInt() * 4 + 8
            if (base < 0 || data.size < base + size + 4) return null
            val current = read(b, base, size)
            val count = b.getInt(base + size)
            if (count < 0 || count > 1000 || data.size < base + size + 4 + count * size) return null
            return Listing(current, List(count) { read(b, base + size + 4 + it * size, size) })
        }

        fun parseValue(data: ByteArray): Long? {
            if (data.size < 8) return null
            val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val size = b.getInt(4)
            if ((size != 2 && size != 4) || data.size < 8 + size) return null
            return read(b, 8, size)
        }

        fun packValue(code: Int, size: Int, value: Long): ByteArray {
            val b = ByteBuffer.allocate(8 + size).order(ByteOrder.LITTLE_ENDIAN).putInt(code).putInt(size)
            if (size == 2) b.putShort(value.toShort()) else b.putInt(value.toInt())
            return b.array()
        }

        fun decode(key: SettingKey, raw: Long): Choice = when (key) {
            SettingKey.SHUTTER -> when {
                raw == 0xFFFFFFFFL -> Choice(raw, "Bulb")
                raw and 0x80000000L != 0L -> ((raw and 0x7FFFFFFFL) / 1000.0).let { if (it > 0) Choice(raw, Labels.shutter(it), it) else Choice(raw, "?") }
                raw == 0L -> Choice(raw, "?")
                else -> (1000.0 / raw).let { Choice(raw, Labels.shutter(it), it) }
            }
            SettingKey.APERTURE -> if (raw == 0L) Choice(raw, "f/--") else (raw / 10.0).let { Choice(raw, Labels.aperture(it), it) }
            SettingKey.ISO -> if (raw == 0L || raw >= 0xFFFFFFF0L) Choice(raw, "ISO Auto") else Choice(raw, "ISO $raw", raw.toDouble())
            SettingKey.EV -> ((if (raw and 0x8000L != 0L) -(raw and 0x7FFFL) else raw) / 3.0).let { Choice(raw, Labels.ev(it), if (abs(it) < 1e-9) 0.0 else it) }
            else -> Choice(raw, "%X".format(raw))
        }
    }
}
