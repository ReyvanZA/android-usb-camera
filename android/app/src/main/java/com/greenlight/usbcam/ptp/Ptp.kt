package com.greenlight.usbcam.ptp

import java.nio.ByteBuffer
import java.nio.ByteOrder

object Ptp {
    const val TYPE_COMMAND = 1
    const val TYPE_DATA = 2
    const val TYPE_RESPONSE = 3
    const val TYPE_EVENT = 4

    const val VENDOR_CANON = 0x04A9
    const val VENDOR_NIKON = 0x04B0
    const val VENDOR_SONY = 0x054C
    const val VENDOR_FUJI = 0x04CB
    const val VENDOR_PANASONIC = 0x04DA
    const val VENDOR_OLYMPUS = 0x07B4
    const val VENDOR_PENTAX = 0x25FB
    const val VENDOR_LEICA = 0x1A98
    const val VENDOR_OMSYSTEM = 0x33A2
    const val VENDOR_PENTAX_OLD = 0x0A17
    const val VENDOR_RICOH = 0x05CA

    const val OC_GetDeviceInfo = 0x1001
    const val OC_OpenSession = 0x1002
    const val OC_CloseSession = 0x1003
    const val OC_GetStorageIDs = 0x1004
    const val OC_GetObjectHandles = 0x1007
    const val OC_GetObjectInfo = 0x1008
    const val OC_GetObject = 0x1009
    const val OC_GetThumb = 0x100A
    const val OC_DeleteObject = 0x100B
    const val OC_InitiateCapture = 0x100E
    const val OC_TerminateOpenCapture = 0x1018
    const val OC_InitiateOpenCapture = 0x101C
    const val OC_GetDevicePropDesc = 0x1014
    const val OC_GetDevicePropValue = 0x1015
    const val OC_SetDevicePropValue = 0x1016

    const val RC_OK = 0x2001
    const val RC_GeneralError = 0x2002
    const val RC_SessionNotOpen = 0x2003
    const val RC_OperationNotSupported = 0x2005
    const val RC_DeviceBusy = 0x2019
    const val RC_SessionAlreadyOpen = 0x201E
    const val RC_InvalidDevicePropValue = 0x201C
    const val RC_AccessDenied = 0x200F
    const val RC_StoreNotAvailable = 0x2013
    const val RC_NikonHardwareError = 0xA001
    const val RC_NikonOutOfFocus = 0xA002
    const val RC_NikonChangeModeFailed = 0xA003
    const val RC_NikonInvalidStatus = 0xA004
    const val RC_NikonSetPropertyNotSupported = 0xA005
    const val RC_NikonWrongCameraState = 0xA006
    const val RC_NikonWrongCameraMode = 0xA007

    const val EC_ObjectAdded = 0x4002
    const val EC_DevicePropChanged = 0x4006
    const val EC_CaptureComplete = 0x400D

    const val DPC_BatteryLevel = 0x5001
    const val DPC_WhiteBalance = 0x5005
    const val DPC_FNumber = 0x5007
    const val DPC_FocusMode = 0x500A
    const val DPC_ExposureMeteringMode = 0x500B
    const val DPC_FlashMode = 0x500C
    const val DPC_ExposureTime = 0x500D
    const val DPC_ExposureProgramMode = 0x500E
    const val DPC_ExposureIndex = 0x500F
    const val DPC_ExposureBiasCompensation = 0x5010

    const val OFC_EXIF_JPEG = 0x3801
    const val OFC_JFIF = 0x3808
    const val OFC_Association = 0x3001

    const val DT_INT8 = 1; const val DT_UINT8 = 2; const val DT_INT16 = 3; const val DT_UINT16 = 4
    const val DT_INT32 = 5; const val DT_UINT32 = 6; const val DT_INT64 = 7; const val DT_UINT64 = 8
    const val DT_STR = 0xFFFF

    fun responseName(code: Int) = when (code) {
        RC_OK -> "OK"
        RC_GeneralError -> "general error"
        RC_SessionNotOpen -> "session not open"
        RC_OperationNotSupported -> "not supported"
        RC_DeviceBusy -> "busy"
        RC_AccessDenied -> "access denied"
        RC_StoreNotAvailable -> "card not ready"
        RC_InvalidDevicePropValue -> "invalid value"
        RC_NikonHardwareError -> "camera hardware error"
        RC_NikonOutOfFocus -> "out of focus"
        RC_NikonChangeModeFailed -> "mode change failed"
        RC_NikonInvalidStatus -> "invalid camera status"
        RC_NikonSetPropertyNotSupported -> "setting not supported"
        RC_NikonWrongCameraState -> "wrong camera state"
        RC_NikonWrongCameraMode -> "wrong camera mode"
        else -> "0x%04X".format(code)
    }
}

class PtpReader(val bytes: ByteArray, start: Int = 0) {
    private val b: ByteBuffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).also { it.position(start) }
    var pos: Int
        get() = b.position()
        set(v) { b.position(v) }
    val remaining get() = b.remaining()

    fun u8() = b.get().toInt() and 0xFF
    fun u16() = b.short.toInt() and 0xFFFF
    fun u32() = b.int.toLong() and 0xFFFFFFFFL
    fun i32() = b.int
    fun u64() = b.long
    fun skip(n: Int) { b.position(b.position() + n) }

    fun string(): String {
        val n = u8()
        if (n == 0) return ""
        val sb = StringBuilder()
        repeat(n) { val c = u16(); if (c != 0) sb.append(c.toChar()) }
        return sb.toString()
    }

    fun u16Array(): List<Int> = List(u32().toInt().coerceIn(0, 100_000)) { u16() }

    fun value(type: Int): Long = when (type) {
        Ptp.DT_INT8 -> b.get().toLong()
        Ptp.DT_UINT8 -> u8().toLong()
        Ptp.DT_INT16 -> b.short.toLong()
        Ptp.DT_UINT16 -> u16().toLong()
        Ptp.DT_INT32 -> b.int.toLong()
        Ptp.DT_UINT32 -> u32()
        Ptp.DT_INT64, Ptp.DT_UINT64 -> b.long
        0x9, 0xA -> { b.long; b.long }
        Ptp.DT_STR -> { string(); 0L }
        else -> if (type and 0x4000 != 0) {
            val n = u32().toInt().coerceIn(0, 100_000); repeat(n) { value(type and 0xFF) }; 0L
        } else throw IllegalArgumentException("unknown PTP data type $type")
    }
}

class DeviceInfo(data: ByteArray) {
    val vendorExtensionId: Long
    val operations: Set<Int>
    val events: Set<Int>
    val properties: Set<Int>
    val manufacturer: String
    val model: String
    val version: String

    init {
        val r = PtpReader(data)
        r.u16(); vendorExtensionId = r.u32(); r.u16(); r.string(); r.u16()
        operations = r.u16Array().toSet()
        events = r.u16Array().toSet()
        properties = r.u16Array().toSet()
        r.u16Array(); r.u16Array()
        manufacturer = r.string(); model = r.string(); version = r.string()
    }

    fun supports(op: Int) = op in operations
}

class PropDesc(
    val code: Int,
    val type: Int,
    val writable: Boolean,
    val current: Long,
    val allowed: List<Long>,
    val enabled: Boolean = true,
) {
    companion object {
        fun parse(r: PtpReader, sony: Boolean = false, sonyV3: Boolean = false): PropDesc {
            val code = r.u16(); val type = r.u16()
            val getSet = r.u8()
            val flag = if (sony) r.u8() else 1
            r.value(type)
            val current = r.value(type)
            val form = r.u8()
            var allowed = when (form) {
                1 -> {
                    val min = r.value(type); val max = r.value(type); val step = r.value(type)
                    if (step <= 0 || (max - min) / step > 400) emptyList()
                    else generateSequence(min) { it + step }.takeWhile { it <= max }.toList()
                }
                2 -> List(r.u16()) { r.value(type) }
                else -> emptyList()
            }

            if (sony && form == 2 && r.remaining >= 2) {
                val mark = r.pos
                val n = r.u16()
                if (n < 0x200) allowed = List(n) { r.value(type) } else r.pos = mark
            }
            val writable = if (sony) SonyDriver.writable(sonyV3, code, getSet, flag) else getSet == 1
            return PropDesc(code, type, writable, current, allowed)
        }

        fun encode(type: Int, v: Long): ByteArray {
            val size = when (type) {
                Ptp.DT_INT8, Ptp.DT_UINT8 -> 1
                Ptp.DT_INT16, Ptp.DT_UINT16 -> 2
                Ptp.DT_INT64, Ptp.DT_UINT64 -> 8
                else -> 4
            }
            val b = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
            when (size) { 1 -> b.put(v.toByte()); 2 -> b.putShort(v.toShort()); 8 -> b.putLong(v); else -> b.putInt(v.toInt()) }
            return b.array()
        }
    }
}

class ObjectInfo(data: ByteArray) {
    val format: Int
    val size: Long
    val filename: String
    init {
        val r = PtpReader(data)
        r.u32(); format = r.u16(); r.u16(); size = r.u32()
        r.u16(); r.u32(); r.u32(); r.u32(); r.u32(); r.u32(); r.u32(); r.u32(); r.u16(); r.u32(); r.u32()
        filename = r.string()
    }
    val isJpeg get() = format == Ptp.OFC_EXIF_JPEG || format == Ptp.OFC_JFIF || filename.endsWith(".jpg", true) || filename.endsWith(".jpeg", true)
}

fun monotonicMs(): Long = System.nanoTime() / 1_000_000

fun le32(v: Int): ByteArray = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

fun extractJpeg(data: ByteArray, from: Int = 0): ByteArray? {
    var start = -1
    for (i in from until data.size - 1) if (data[i] == 0xFF.toByte() && data[i + 1] == 0xD8.toByte()) { start = i; break }
    if (start < 0) return null
    var end = data.size
    for (i in data.size - 2 downTo start + 2) if (data[i] == 0xFF.toByte() && data[i + 1] == 0xD9.toByte()) { end = i + 2; break }
    return data.copyOfRange(start, end)
}
