package com.greenlight.usbcam.ptp

import androidx.annotation.StringRes
import com.greenlight.usbcam.R

enum class SettingKey(@StringRes val text: Int) {
    MODE(R.string.setting_mode), SHUTTER(R.string.setting_shutter), APERTURE(R.string.setting_aperture), ISO(R.string.setting_iso),
    ISO_AUTO(R.string.setting_iso_auto), EV(R.string.setting_ev), WB(R.string.white_balance), FOCUS(R.string.focus), FLASH(R.string.flash)
}

data class Choice(val raw: Long, val label: String, val number: Double? = null) {
    val isBulb get() = label == "Bulb"
}

data class Setting(val key: SettingKey, val current: Choice?, val choices: List<Choice>, val writable: Boolean) {
    val canChange get() = writable && choices.size > 1
}

data class NewObject(val handle: Int, val name: String? = null, val jpeg: Boolean? = null)

fun settingsMap(): MutableMap<SettingKey, Setting> = java.util.concurrent.ConcurrentSkipListMap()

abstract class CameraDriver(val ptp: PtpConnection, val info: DeviceInfo) {
    abstract val family: String
    val model get() = info.model.ifBlank { ptp.device.productName ?: "Camera" }

    val settings: MutableMap<SettingKey, Setting> = settingsMap()
    @Volatile var battery: String? = null; protected set
    @Volatile var shotsLeft: Int? = null; protected set

    val isoAuto get() = isoAuto(settings[SettingKey.ISO_AUTO], settings[SettingKey.ISO])

    open val canLiveView = false
    open val liveViewTested = false
    open val canFocus = false
    open val canAutofocus get() = canFocus
    open val canBulb = false
    open val canMovie = false

    abstract fun start()

    open fun stop() {}

    abstract fun poll(): List<NewObject>
    abstract fun set(key: SettingKey, choice: Choice)

    abstract fun capture()

    open fun switchToManualFocus(): Choice? {
        val s = settings[SettingKey.FOCUS] ?: throw UnsupportedOperationException("manual focus")
        val mf = s.choices.firstOrNull { it.label == "MF" }
        if (!s.canChange || mf == null) throw UnsupportedOperationException("manual focus")
        val before = s.current
        set(SettingKey.FOCUS, mf)
        return before
    }

    open fun waitCaptureDone(timeoutMs: Long): List<NewObject> {
        val until = monotonicMs() + timeoutMs
        val found = mutableListOf<NewObject>()
        while (monotonicMs() < until) {
            found += poll()
            if (found.isNotEmpty()) break
            Thread.sleep(150)
        }
        return found
    }

    open fun bulbStart() { throw UnsupportedOperationException("bulb") }
    open fun bulbEnd() {}

    fun bulbChoice() = settings[SettingKey.SHUTTER]?.choices?.firstOrNull { it.isBulb }

    open fun liveViewStart() {}
    open fun liveViewStop() {}

    open fun liveViewFrame(): ByteArray? = null

    open fun autofocus() {}

    open fun focusDrive(steps: Int) {}

    open fun movieStart() {}
    open fun movieStop() {}

    open fun objectInfo(handle: Int): ObjectInfo? = try {
        ObjectInfo(whileStoreBusy { ptp.transact(Ptp.OC_GetObjectInfo, handle).data })
    } catch (t: Throwable) { null }

    open fun download(handle: Int): ByteArray = whileStoreBusy { ptp.transact(Ptp.OC_GetObject, handle, timeoutMs = 60_000, maxData = PtpConnection.downloadLimit()).data }

    open fun thumbnail(handle: Int): ByteArray? = try {
        if (info.supports(Ptp.OC_GetThumb)) whileStoreBusy { ptp.transact(Ptp.OC_GetThumb, handle, timeoutMs = 15_000).data } else null
    } catch (t: Throwable) { null }

    fun describeStorage(): String = try {
        val ids = PtpReader(ptp.transact(Ptp.OC_GetStorageIDs).data).let { r -> List(r.u32().toInt().coerceIn(0, 16)) { r.u32() } }
        val handles = PtpReader(ptp.transact(Ptp.OC_GetObjectHandles, -1, 0, 0).data).let { r -> List(r.u32().toInt().coerceIn(0, 100_000)) { r.u32() } }
        "storages ${ids.joinToString { "%X".format(it) }}, ${handles.size} objects, last ${handles.takeLast(5).joinToString { "%X".format(it) }}"
    } catch (t: Throwable) { "couldn't list storage: ${t.message}" }

    protected fun <T> whileStoreBusy(block: () -> T): T {
        var tries = 0
        while (true) {
            try { return block() } catch (e: PtpException) {
                val busy = e.code == Ptp.RC_StoreNotAvailable || e.code == Ptp.RC_DeviceBusy
                if (!busy || ++tries >= 40) throw e
                Thread.sleep(500)
            }
        }
    }

    open val mustDownload = false

    protected fun safe(block: () -> Unit) = com.greenlight.usbcam.safe(family, block)

    protected fun retryBusy(tries: Int = 25, block: () -> Unit) {
        var n = 0
        while (true) {
            try { block(); return } catch (e: PtpException) {
                if (e.code != Ptp.RC_DeviceBusy || ++n >= tries) throw e
                Thread.sleep(200)
            }
        }
    }

    protected open fun lists(code: Int) = code in info.properties

    protected fun desc(code: Int): PropDesc? = try {
        if (lists(code)) PropDesc.parse(PtpReader(ptp.transact(Ptp.OC_GetDevicePropDesc, code).data)) else null
    } catch (t: Throwable) { null }

    protected fun putStd(code: Int, type: Int, v: Long) =
        retryBusy { ptp.transact(Ptp.OC_SetDevicePropValue, code, dataOut = PropDesc.encode(type, v)) }

    companion object {
        fun isoAuto(auto: Setting?, iso: Setting?): Boolean =
            auto?.current?.let { it.raw != 0L } ?: (iso?.current?.let { it.number == null } ?: false)

        enum class Family { CANON, NIKON, SONY, FUJI, PANASONIC, OLYMPUS, PENTAX, STANDARD }

        fun pick(vid: Int, ext: Long, ops: Set<Int>, props: Set<Int>, maker: String, model: String, panasonicAnswers: () -> Boolean): Family = when {
            vid == Ptp.VENDOR_CANON && CanonDriver.OC_GetEvent in ops -> Family.CANON
            vid == Ptp.VENDOR_NIKON || ext == 0x0AL -> Family.NIKON
            vid == Ptp.VENDOR_SONY && SonyDriver.OC_SDIOConnect in ops -> Family.SONY
            vid == Ptp.VENDOR_FUJI && FujiDriver.matches(props) -> Family.FUJI
            OlympusDriver.matches(maker, model) -> Family.OLYMPUS
            vid == Ptp.VENDOR_PANASONIC && (PanasonicDriver.OC_GetProperty in ops || (ext == PanasonicDriver.EXTENSION && panasonicAnswers())) -> Family.PANASONIC
            PentaxDriver.matches(vid, ext) -> Family.PENTAX
            else -> Family.STANDARD
        }

        fun create(ptp: PtpConnection, info: DeviceInfo): CameraDriver {
            val family = pick(ptp.device.vendorId, info.vendorExtensionId, info.operations, info.properties,
                info.manufacturer, info.model) { PanasonicDriver.probe(ptp) }
            return when (family) {
                Family.CANON -> CanonDriver(ptp, info)
                Family.NIKON -> NikonDriver(ptp, info)
                Family.SONY -> SonyDriver(ptp, info)
                Family.FUJI -> FujiDriver(ptp, info)
                Family.PANASONIC -> PanasonicDriver(ptp, info)
                Family.OLYMPUS -> OlympusDriver(ptp, info)
                Family.PENTAX -> PentaxDriver(ptp, info)
                Family.STANDARD -> StandardDriver(ptp, info)
            }
        }
    }
}
