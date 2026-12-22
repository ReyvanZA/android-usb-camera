package com.greenlight.usbcam.ptp

class OlympusDriver(ptp: PtpConnection, info: DeviceInfo) : StandardDriver(ptp, info) {
    override val family = "Olympus"
    override val canLiveView get() = info.supports(OC_LiveViewImage)
    override val canBulb get() = info.supports(OC_Capture)
    override val canFocus get() = info.supports(OC_FocusDrive)
    override val canAutofocus = false
    override val canMovie get() = info.supports(OC_MovieButton)
    override val objectAddedEvents = setOf(Ptp.EC_ObjectAdded, EC_ObjectAdded, EC_ObjectAddedNew)
    override val propCodes = mapOf(
        SettingKey.MODE to Ptp.DPC_ExposureProgramMode,
        SettingKey.SHUTTER to DPC_ShutterSpeed,
        SettingKey.APERTURE to DPC_Aperture,
        SettingKey.ISO to DPC_ISO,
        SettingKey.EV to DPC_ExposureCompensation,
    )

    private var liveSizeSet = false

    override fun choice(key: SettingKey, raw: Long): Choice = when (key) {
        SettingKey.SHUTTER, SettingKey.APERTURE, SettingKey.ISO -> decode(key, raw)
        else -> super.choice(key, raw)
    }

    private fun press() { retryBusy { ptp.transact(OC_Capture, PRESS) } }
    private fun release() { retryBusy { ptp.transact(OC_Capture, RELEASE) } }

    override fun capture() {
        if (!info.supports(OC_Capture)) return super.capture()
        armCapture()
        try { press() } catch (t: Throwable) { safe { release() }; throw t }
        release()
        Thread.sleep(50)
        ptp.transact(OC_ChangedProperties, check = false, quiet = true)
    }

    override fun bulbStart() {
        armCapture()
        try { press() } catch (t: Throwable) { safe { release() }; throw t }
    }

    override fun bulbEnd() = release()

    override fun liveViewStart() {
        val r = ptp.transact(Ptp.OC_GetDevicePropValue, DPC_LiveViewSize, check = false)
        val size = if (r.ok && r.data.size >= 4) PtpReader(r.data).u32() else 0L
        if (size == 0L) {
            putStd(DPC_LiveViewSize, Ptp.DT_UINT32, LIVE_SIZE)
            liveSizeSet = true
        }
    }

    override fun liveViewStop() {
        if (!liveSizeSet) return
        liveSizeSet = false
        safe { putStd(DPC_LiveViewSize, Ptp.DT_UINT32, 0) }
    }

    override fun stop() {
        safe { liveViewStop() }
    }

    override fun liveViewFrame(): ByteArray? {
        val r = ptp.transact(OC_LiveViewImage, 1, check = false, quiet = true)
        return if (r.ok && r.data.size >= MIN_FRAME) extractJpeg(r.data) else null
    }

    override fun focusDrive(steps: Int) {
        if (!info.supports(OC_FocusDrive)) return
        retryBusy { ptp.transact(OC_FocusDrive, if (steps < 0) NEAR else FAR, driveSize(steps)) }
    }

    private fun movieButton() {
        retryBusy { ptp.transact(OC_MovieButton, 1) }
        Thread.sleep(100)
        retryBusy { ptp.transact(OC_MovieButton, 0) }
    }

    override fun movieStart() = movieButton()
    override fun movieStop() = movieButton()

    companion object {
        const val OC_Capture = 0x9481
        const val OC_LiveViewImage = 0x9484
        const val OC_ChangedProperties = 0x9486
        const val OC_FocusDrive = 0x9487
        const val OC_MovieButton = 0x948C
        const val EC_ObjectAdded = 0xC002
        const val EC_ObjectAddedNew = 0xC102
        const val DPC_Aperture = 0xD002
        const val DPC_ISO = 0xD007
        const val DPC_ExposureCompensation = 0xD008
        const val DPC_ShutterSpeed = 0xD01C
        const val DPC_LiveViewSize = 0xD06D
        const val PRESS = 3
        const val RELEASE = 6
        const val NEAR = 1
        const val FAR = 2
        const val LIVE_SIZE = 0x04000300L
        const val MIN_FRAME = 1024

        fun matches(maker: String, model: String): Boolean {
            val m = maker.trim().uppercase()
            return (m == "OLYMPUS" || m == "OMSYSTEM" || m == "OM SYSTEM") && (model.startsWith("E-M") || model.startsWith("OM-"))
        }

        fun driveSize(steps: Int): Int = when (kotlin.math.abs(steps)) { 1 -> 0x03; 2 -> 0x0E; else -> 0x3C }

        fun decode(key: SettingKey, raw: Long): Choice = when (key) {
            SettingKey.SHUTTER -> when (raw and 0xFFFFFFFFL) {
                0xFFFFFFFFL -> Choice(raw, "Auto")
                0xFFFFFFFCL -> Choice(raw, "Bulb")
                0xFFFFFFFBL -> Choice(raw, "Time")
                0xFFFFFFFAL -> Choice(raw, "Composite")
                else -> {
                    val x = (raw ushr 16) and 0xFFFF; val y = raw and 0xFFFF
                    if (x == 0L || y == 0L) Choice(raw, "?") else (x.toDouble() / y).let { Choice(raw, Labels.shutter(it), it) }
                }
            }
            SettingKey.APERTURE -> if (raw == 0L) Choice(raw, "f/--") else (raw / 10.0).let { Choice(raw, Labels.aperture(it), it) }
            SettingKey.ISO -> when (raw and 0xFFFFL) {
                0xFFFFL -> Choice(raw, "ISO Auto")
                0xFFFDL -> Choice(raw, "ISO Low")
                else -> Choice(raw, "ISO $raw", raw.toDouble())
            }
            else -> Choice(raw, "%X".format(raw))
        }
    }
}
