package com.greenlight.usbcam.ptp

class NikonDriver(ptp: PtpConnection, info: DeviceInfo) : StandardDriver(ptp, info) {
    override val family = "Nikon"

    override val canLiveView get() = info.supports(OC_StartLiveView) && info.supports(OC_GetLiveViewImg)
    override val canFocus get() = info.supports(OC_AfDrive)
    override val canBulb get() = info.supports(OC_InitiateCaptureRecInMedia) && info.supports(OC_TerminateCapture)
    override val canMovie get() = info.supports(OC_StartMovieRecInCard)
    private var liveView = false
    private val autoIsoCode = autoIsoCode(info.properties)

    override val propCodes: Map<SettingKey, Int>
        get() = autoIsoCode?.let { super.propCodes + (SettingKey.ISO_AUTO to it) } ?: super.propCodes

    override fun start() {
        if (DPC_ApplicationMode in info.properties) safe { putStd(DPC_ApplicationMode, Ptp.DT_UINT8, 1) }
        super.start()
    }

    override fun stop() {
        if (liveView) safe { liveViewStop() }
        if (DPC_ApplicationMode in info.properties) safe { putStd(DPC_ApplicationMode, Ptp.DT_UINT8, 0) }
    }

    override fun readEvents() {
        if (!info.supports(OC_CheckEvent)) return super.readEvents()
        val data = try { ptp.transact(OC_CheckEvent).data } catch (e: PtpException) { return }
        val r = PtpReader(data)
        if (r.remaining < 2) return
        repeat(r.u16()) {
            if (r.remaining < 6) return
            val code = r.u16(); val p = r.i32()
            onEvent(code, p)
        }
    }

    override fun capture() {
        armCapture()
        if (info.supports(OC_InitiateCaptureRecInMedia)) {
            retryBusy { ptp.transact(OC_InitiateCaptureRecInMedia, -1, 0) }
        } else {
            retryBusy { ptp.transact(Ptp.OC_InitiateCapture, 0, 0) }
        }
    }

    override fun waitCaptureDone(timeoutMs: Long): List<NewObject> {
        waitReady(timeoutMs)
        return super.waitCaptureDone(6000)
    }

    private fun waitReady(timeoutMs: Long) {
        if (!info.supports(OC_DeviceReady)) { Thread.sleep(500); return }
        val until = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < until) {
            val r = ptp.transact(OC_DeviceReady, check = false)
            if (r.code != Ptp.RC_DeviceBusy) return
            Thread.sleep(100)
        }
    }

    override fun bulbStart() {
        armCapture()
        retryBusy { ptp.transact(OC_InitiateCaptureRecInMedia, -1, 0) }
    }

    override fun bulbEnd() {
        retryBusy { ptp.transact(OC_TerminateCapture, 0, 0) }
    }

    override fun liveViewStart() {
        if (DPC_RecordingMedia in info.properties) safe { putStd(DPC_RecordingMedia, Ptp.DT_UINT8, 0) }
        retryBusy { ptp.transact(OC_StartLiveView) }
        waitReady(3000)
        liveView = true
    }

    override fun liveViewStop() {
        liveView = false
        safe { ptp.transact(OC_EndLiveView) }
        waitReady(2000)
    }

    override fun liveViewFrame(): ByteArray? {
        val r = ptp.transact(OC_GetLiveViewImg, check = false)
        if (!r.ok) {
            if (r.code == RC_NotLiveView) liveView = false
            return null
        }

        return extractJpeg(r.data, 64.coerceAtMost(r.data.size))
    }

    override fun autofocus() {
        retryBusy { ptp.transact(OC_AfDrive) }
        waitReady(5000)
    }

    override fun focusDrive(steps: Int) {
        if (!info.supports(OC_MfDrive)) return
        val amount = when (kotlin.math.abs(steps)) { 1 -> 20; 2 -> 200; else -> 1000 }
        retryBusy { ptp.transact(OC_MfDrive, if (steps < 0) 1 else 2, amount) }
        waitReady(3000)
    }

    override fun movieStart() { retryBusy { ptp.transact(OC_StartMovieRecInCard) } }
    override fun movieStop() { retryBusy { ptp.transact(OC_EndMovieRec) } }

    companion object {
        const val OC_AfDrive = 0x90C1
        const val OC_CheckEvent = 0x90C7
        const val OC_DeviceReady = 0x90C8
        const val OC_StartLiveView = 0x9201
        const val OC_EndLiveView = 0x9202
        const val OC_GetLiveViewImg = 0x9203
        const val OC_MfDrive = 0x9204
        const val OC_InitiateCaptureRecInMedia = 0x9207
        const val OC_StartMovieRecInCard = 0x920A
        const val OC_EndMovieRec = 0x920B
        const val OC_TerminateCapture = 0x920C
        const val RC_NotLiveView = 0xA00B
        const val DPC_RecordingMedia = 0xD10B
        const val DPC_ApplicationMode = 0xD1F0
        const val DPC_ISOAuto = 0xD054
        const val DPC_ISOAutoNew = 0xD16A

        fun autoIsoCode(properties: Set<Int>): Int? = listOf(DPC_ISOAuto, DPC_ISOAutoNew).firstOrNull { it in properties }
    }
}
