package com.greenlight.usbcam.ptp

import android.util.Log
import com.greenlight.usbcam.TAG

open class StandardDriver(ptp: PtpConnection, info: DeviceInfo) : CameraDriver(ptp, info) {
    override val family = "PTP"
    protected val descs = mutableMapOf<SettingKey, PropDesc>()
    private val pending = mutableListOf<NewObject>()
    private var captureDone = false
    private var lastFullRead = 0L
    private var dirty = true

    protected open val propCodes = mapOf(
        SettingKey.MODE to Ptp.DPC_ExposureProgramMode,
        SettingKey.SHUTTER to Ptp.DPC_ExposureTime,
        SettingKey.APERTURE to Ptp.DPC_FNumber,
        SettingKey.ISO to Ptp.DPC_ExposureIndex,
        SettingKey.EV to Ptp.DPC_ExposureBiasCompensation,
        SettingKey.WB to Ptp.DPC_WhiteBalance,
        SettingKey.FOCUS to Ptp.DPC_FocusMode,
        SettingKey.FLASH to Ptp.DPC_FlashMode,
    )

    override fun start() { readAll() }

    protected open val objectAddedEvents = setOf(Ptp.EC_ObjectAdded, 0xC101)

    protected fun readAll() {
        readSettings()
        lastFullRead = monotonicMs()
        dirty = false
    }

    protected open fun readSettings() {
        for ((key, code) in propCodes) {
            val d = desc(code) ?: continue
            descs[key] = d
            settings[key] = toSetting(key, d)
        }
        desc(Ptp.DPC_BatteryLevel)?.let { battery = "${it.current}%" }
    }

    protected fun toSetting(key: SettingKey, d: PropDesc): Setting {
        val allowed = if (key == SettingKey.ISO_AUTO && d.allowed.size < 2) listOf(0L, 1L) else d.allowed
        val choices = allowed.map { choice(key, it) }
        return Setting(key, choice(key, d.current), choices, d.writable && d.enabled)
    }

    protected open fun choice(key: SettingKey, raw: Long): Choice = when (key) {
        SettingKey.SHUTTER -> when (raw) {
            0xFFFFFFFFL, 0x7FFFFFFFL -> Choice(raw, "Bulb")
            0xFFFFFFFDL, 0x7FFFFFFDL -> Choice(raw, "Time")
            0xFFFFFFFEL -> Choice(raw, "x 200")
            else -> (raw / 10000.0).let { Choice(raw, Labels.shutter(it), it) }
        }
        SettingKey.APERTURE -> (raw / 100.0).let { Choice(raw, Labels.aperture(it), it) }
        SettingKey.ISO -> if (raw == 0xFFFFL || raw == 0xFFFFFFL || raw == 0L) Choice(raw, "ISO Auto")
                          else Choice(raw, "ISO $raw", raw.toDouble())
        SettingKey.ISO_AUTO -> Choice(raw, Labels.onOff(raw))
        SettingKey.EV -> (raw.toShort() / 1000.0).let { Choice(raw, Labels.ev(it), it) }
        SettingKey.WB -> Choice(raw, Labels.whiteBalance(raw))
        SettingKey.MODE -> Choice(raw, Labels.program(raw))
        SettingKey.FOCUS -> Choice(raw, Labels.focusMode(raw))
        SettingKey.FLASH -> Choice(raw, Labels.flashMode(raw))
    }

    override fun poll(): List<NewObject> {
        readEvents()
        if (dirty || monotonicMs() - lastFullRead > 5000) readAll()
        return takePending()
    }

    protected fun takePending(): List<NewObject> = pending.toList().also { pending.clear() }

    protected open fun readEvents() {
        repeat(MAX_EVENTS_PER_READ) {
            val ev = ptp.readEvent(20) ?: return
            onEvent(ev[0], ev[1])
        }
    }

    protected fun onEvent(code: Int, p1: Int) {
        when (code) {
            in objectAddedEvents -> if (pending.size < MAX_PENDING) pending += NewObject(p1)
            Ptp.EC_DevicePropChanged -> dirty = true
            Ptp.EC_CaptureComplete -> captureDone = true
        }
    }

    override fun set(key: SettingKey, choice: Choice) {
        val code = propCodes[key] ?: return
        val d = descs[key] ?: desc(code) ?: return
        putStd(code, d.type, choice.raw)
        dirty = true
        readAll()
    }

    protected fun armCapture() { captureDone = false }

    override fun capture() {
        armCapture()
        retryBusy { ptp.transact(Ptp.OC_InitiateCapture, 0, 0) }
    }

    override fun waitCaptureDone(timeoutMs: Long): List<NewObject> {
        if (!ptp.hasEvents) { Thread.sleep(1500); return emptyList() }
        val until = monotonicMs() + timeoutMs
        val found = mutableListOf<NewObject>()
        var firstFileAt = 0L
        while (monotonicMs() < until && !ptp.closed) {
            readEvents()
            found += takePending()
            if (captureDone) break
            if (found.isNotEmpty()) {
                if (Ptp.EC_CaptureComplete !in info.events) break
                if (firstFileAt == 0L) firstFileAt = monotonicMs()
                else if (monotonicMs() - firstFileAt >= COMPLETE_GRACE_MS) break
            }
            Thread.sleep(100)
        }
        Log.d(TAG, "capture done=$captureDone files=${found.size}")
        return found
    }

    private companion object {
        const val COMPLETE_GRACE_MS = 1500L
        const val MAX_EVENTS_PER_READ = 64
        const val MAX_PENDING = 1000
    }
}
