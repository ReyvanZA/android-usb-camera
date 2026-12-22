package com.greenlight.usbcam.ptp

class PentaxDriver(ptp: PtpConnection, info: DeviceInfo) : StandardDriver(ptp, info) {
    override val family = "Pentax"

    private val ownShutter = DPC_ShutterSpeed in info.properties

    override val propCodes: Map<SettingKey, Int>
        get() = if (ownShutter) super.propCodes + (SettingKey.SHUTTER to DPC_ShutterSpeed) else super.propCodes

    override fun choice(key: SettingKey, raw: Long): Choice =
        if (key == SettingKey.SHUTTER && ownShutter) shutter(raw) else super.choice(key, raw)

    companion object {
        const val EXTENSION = 0x0DL
        const val DPC_ShutterSpeed = 0xD00F

        fun matches(vid: Int, ext: Long) =
            vid == Ptp.VENDOR_PENTAX || vid == Ptp.VENDOR_PENTAX_OLD || vid == Ptp.VENDOR_RICOH || ext == EXTENSION

        fun shutter(raw: Long): Choice {
            if (raw == 0L) return Choice(raw, "Auto")
            val below = (raw ushr 32) and 0xFFFFFFFFL
            val above = raw and 0xFFFFFFFFL
            if (below == 0L || above == 0L) return Choice(raw, "?")
            return (above.toDouble() / below).let { Choice(raw, Labels.shutter(it), it) }
        }
    }
}
