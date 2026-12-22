package com.greenlight.usbcam.ptp

class FujiDriver(ptp: PtpConnection, info: DeviceInfo) : StandardDriver(ptp, info) {
    override val family = "Fujifilm"
    override val canLiveView get() = info.supports(Ptp.OC_InitiateOpenCapture)
    override val canBulb = true
    override val objectAddedEvents = setOf(Ptp.EC_ObjectAdded, EC_ObjectAdded)

    private var liveTransaction: Int? = null
    private var resumeLive = false
    private var before: Set<Int> = emptySet()

    override fun lists(code: Int) = code in info.properties || code in UNLISTED

    override fun start() {
        safe { putStd(DPC_PriorityMode, Ptp.DT_UINT16, PRIORITY_USB) }
        super.start()
    }

    override fun stop() {
        if (liveTransaction != null) safe { liveViewStop() }
        safe { putStd(DPC_PriorityMode, Ptp.DT_UINT16, PRIORITY_CAMERA) }
    }

    override fun choice(key: SettingKey, raw: Long): Choice = when (key) {
        SettingKey.SHUTTER -> shutter(raw)
        SettingKey.ISO -> iso(raw)
        else -> super.choice(key, raw)
    }

    private fun action(code: Long) {
        putStd(DPC_Action, Ptp.DT_UINT16, code)
        retryBusy { ptp.transact(Ptp.OC_InitiateCapture, 0, 0) }
    }

    private fun focus() {
        action(ACTION_FOCUS)
        val until = System.currentTimeMillis() + AF_WAIT_MS
        var state = AF_BUSY
        while (state == AF_BUSY && System.currentTimeMillis() < until) {
            Thread.sleep(50)
            val r = ptp.transact(Ptp.OC_GetDevicePropValue, DPC_AfStatus, check = false, quiet = true)
            state = if (r.ok && r.data.size >= 2) PtpReader(r.data).u16() else AF_OK
        }
        if (state == AF_FAILED) {
            safe { action(ACTION_CANCEL) }
            resume()
            throw PtpException(Ptp.RC_NikonOutOfFocus, Ptp.OC_InitiateCapture)
        }
    }

    private fun prepare() {
        armCapture()
        if (liveTransaction != null) { resumeLive = true; liveViewStop() }
        before = handles()
    }

    private fun resume() {
        if (!resumeLive) return
        resumeLive = false
        safe { liveViewStart() }
    }

    override fun capture() {
        prepare()
        focus()
        action(ACTION_SHOOT)
    }

    override fun bulbStart() {
        prepare()
        focus()
        action(ACTION_BULB_START)
    }

    override fun bulbEnd() = action(ACTION_BULB_END)

    override fun waitCaptureDone(timeoutMs: Long): List<NewObject> {
        try {
            val found = super.waitCaptureDone(timeoutMs)
            if (found.isNotEmpty()) return found
            return newHandles(before, handles()).filter { objectInfo(it)?.format != Ptp.OFC_Association }.map { NewObject(it) }
        } finally {
            resume()
        }
    }

    private fun handles(): Set<Int> = try {
        val r = PtpReader(ptp.transact(Ptp.OC_GetObjectHandles, -1, 0, 0).data)
        List(r.u32().toInt().coerceIn(0, 100_000)) { r.i32() }.toSet()
    } catch (t: Throwable) { emptySet() }

    override fun liveViewStart() {
        var last = Ptp.RC_GeneralError
        repeat(5) {
            val r = ptp.transact(Ptp.OC_InitiateOpenCapture, 0, 0, check = false)
            if (r.ok) { liveTransaction = ptp.lastTransactionId; return }
            last = r.code
            Thread.sleep(100)
        }
        throw PtpException(last, Ptp.OC_InitiateOpenCapture)
    }

    override fun liveViewStop() {
        val id = liveTransaction ?: return
        liveTransaction = null
        ptp.transact(Ptp.OC_TerminateOpenCapture, id, check = false)
    }

    override fun liveViewFrame(): ByteArray? {
        if (liveTransaction == null) return null
        val r = ptp.transact(Ptp.OC_GetObject, HANDLE_PREVIEW, check = false, quiet = true)
        if (!r.ok || r.data.isEmpty()) return null
        ptp.transact(Ptp.OC_DeleteObject, HANDLE_PREVIEW, 0, check = false, quiet = true)
        return extractJpeg(r.data)
    }

    companion object {
        const val EC_ObjectAdded = 0xC004
        const val DPC_PriorityMode = 0xD207
        const val DPC_Action = 0xD208
        const val DPC_AfStatus = 0xD209
        const val PRIORITY_CAMERA = 1L
        const val PRIORITY_USB = 2L
        const val ACTION_FOCUS = 0x0200L
        const val ACTION_SHOOT = 0x0304L
        const val ACTION_CANCEL = 0x0004L
        const val ACTION_BULB_START = 0x0500L
        const val ACTION_BULB_END = 0x000CL
        const val AF_BUSY = 1
        const val AF_OK = 2
        const val AF_FAILED = 3
        const val AF_WAIT_MS = 5000L
        const val HANDLE_PREVIEW = 0x80000001.toInt()
        private const val LONG_BASE = 64_000_000L
        private val LONG_SECONDS = mapOf(0L to 60.0, 30L to 120.0, 60L to 240.0, 90L to 480.0, 120L to 900.0, 150L to 1800.0, 180L to 3600.0)
        private val UNLISTED = setOf(Ptp.DPC_ExposureTime, Ptp.DPC_FNumber, Ptp.DPC_ExposureIndex, Ptp.DPC_ExposureBiasCompensation,
            Ptp.DPC_ExposureProgramMode, Ptp.DPC_WhiteBalance, Ptp.DPC_FocusMode, DPC_PriorityMode)

        fun matches(properties: Set<Int>) = DPC_PriorityMode in properties || DPC_Action in properties || DPC_AfStatus in properties

        fun shutter(raw: Long): Choice {
            val v = raw and 0xFFFFFFFFL
            return when {
                v == 0xFFFFFFFFL -> Choice(raw, "Bulb")
                v >= LONG_BASE -> LONG_SECONDS[v - LONG_BASE]?.let { Choice(raw, Labels.shutter(it), it) } ?: Choice(raw, "?")
                v == 0L -> Choice(raw, "?")
                else -> (v / 1_000_000.0).let { Choice(raw, Labels.shutter(it), it) }
            }
        }

        fun iso(raw: Long): Choice {
            if (raw < 0 || raw and 0x80000000L != 0L) return Choice(raw, "ISO Auto")
            val v = raw and 0xFFFFFFL
            return if (v == 0L) Choice(raw, "ISO Auto") else Choice(raw, "ISO $v", v.toDouble())
        }

        fun newHandles(before: Set<Int>, after: Set<Int>): List<Int> = (after - before).sorted()
    }
}
