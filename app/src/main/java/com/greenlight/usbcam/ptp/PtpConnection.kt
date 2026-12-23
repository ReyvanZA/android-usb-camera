package com.greenlight.usbcam.ptp

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import com.greenlight.usbcam.TAG
import com.greenlight.usbcam.ExplainedException
import com.greenlight.usbcam.R

class PtpException(val code: Int, val op: Int) :
    IOException("camera answered ${Ptp.responseName(code)} to operation 0x%04X".format(op))

class PtpConnection private constructor(
    val device: UsbDevice,
    private val conn: UsbDeviceConnection,
    private val intf: UsbInterface,
    private val epIn: UsbEndpoint,
    private val epOut: UsbEndpoint,
    private val epEvent: UsbEndpoint?,
) : Closeable {
    class Response(val code: Int, val params: IntArray, val data: ByteArray) {
        val ok get() = code == Ptp.RC_OK
        fun param(i: Int) = params.getOrElse(i) { 0 }
    }

    private var transactionId = 0
    @Volatile var lastTransactionId = 0; private set

    private val chunk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) 256 * 1024 else 16 * 1024
    private val packet = epIn.maxPacketSize.coerceAtLeast(64)
    private val readBuf = ByteArray(chunk)
    @Volatile var closed = false; private set
    val hasEvents get() = epEvent != null

    @Synchronized
    fun transact(
        op: Int,
        vararg params: Int,
        dataOut: ByteArray? = null,
        timeoutMs: Int = 10_000,
        check: Boolean = true,
        quiet: Boolean = false,
        maxData: Int = MAX_DATA,
    ): Response {
        val t0 = SystemClock.elapsedRealtime()
        val loud = !quiet && op !in QUIET_OPS
        if (loud) Log.i(TAG, "PTP > %04X %s%s".format(op, params.joinToString(" ") { "%X".format(it) }, dataOut?.let { " +${it.size}B" } ?: ""))
        try {
            val r = exchange(op, params, dataOut, timeoutMs, check, maxData)
            if (loud || !r.ok) Log.i(TAG, "PTP < %04X %s data=%dB %d ms".format(r.code, r.params.joinToString(" ") { "%X".format(it) }, r.data.size, SystemClock.elapsedRealtime() - t0))
            return r
        } catch (t: Throwable) {
            Log.w(TAG, "PTP ! %04X failed after %d ms: %s".format(op, SystemClock.elapsedRealtime() - t0, t.message))
            if (t !is PtpException && op != Ptp.OC_OpenSession && !closed) {
                try { recoverLink() } catch (e: Throwable) { Log.w(TAG, "link recovery failed", e) }
            }
            throw t
        }
    }

    private fun exchange(op: Int, params: IntArray, dataOut: ByteArray?, timeoutMs: Int, check: Boolean, maxData: Int): Response {
        if (closed) throw ExplainedException(R.string.err_disconnected, "camera disconnected")
        spill = null
        val tid = if (op == Ptp.OC_OpenSession) { transactionId = 1; 0 } else transactionId++
        lastTransactionId = tid
        send(container(Ptp.TYPE_COMMAND, op, tid, params, null))
        if (dataOut != null) send(container(Ptp.TYPE_DATA, op, tid, IntArray(0), dataOut))

        var data = ByteArray(0)
        var header = readContainerStart(timeoutMs)
        if (header.type == Ptp.TYPE_DATA) {
            data = readDataRest(header, timeoutMs, maxData)
            header = readContainerStart(timeoutMs)
        }
        if (header.type != Ptp.TYPE_RESPONSE) throw ExplainedException(R.string.err_packet, "unexpected PTP container type ${header.type}", header.type)
        val rp = ByteBuffer.wrap(header.first, 12, (header.got - 12).coerceAtLeast(0)).order(ByteOrder.LITTLE_ENDIAN)
        val rparams = IntArray(((header.got - 12) / 4).coerceIn(0, 5)) { rp.int }
        val r = Response(header.code, rparams, data)
        if (check && !r.ok) throw PtpException(r.code, op)
        return r
    }

    @Synchronized
    fun readEvent(timeoutMs: Int): IntArray? {
        val ep = epEvent ?: return null
        if (closed) return null
        val buf = ByteArray(ep.maxPacketSize.coerceAtLeast(24).coerceAtLeast(64))
        val n = conn.bulkTransfer(ep, buf, buf.size, timeoutMs)
        if (n < 12) return null
        val b = ByteBuffer.wrap(buf, 0, n).order(ByteOrder.LITTLE_ENDIAN)
        b.int; val type = b.short.toInt() and 0xFFFF; val code = b.short.toInt() and 0xFFFF; b.int
        if (type != Ptp.TYPE_EVENT) return null
        val out = IntArray(4); out[0] = code
        for (i in 1..3) if (b.remaining() >= 4) out[i] = b.int
        return out
    }

    @Synchronized
    fun clearHalts(resetTransactionId: Boolean = true) {
        val eps = listOfNotNull(epIn, epOut, epEvent)
        val codes = eps.map { conn.controlTransfer(0x02, 0x01, 0, it.address, null, 0, 1000) }
        spill = null
        if (resetTransactionId) transactionId = 0
        Log.i(TAG, "PTP clear halt on ${eps.joinToString { "0x%02X".format(it.address) }} -> $codes")
    }

    @Synchronized
    private fun recoverLink() {
        spill = null
        val lastId = (transactionId - 1).coerceAtLeast(0)
        val cancel = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN).putShort(0x4001).putInt(lastId).array()
        val sent = conn.controlTransfer(0x21, 0x64, 0, intf.id, cancel, cancel.size, 1000)
        Log.i(TAG, "PTP recover: cancel request -> $sent")
        var status: Int? = null
        for (i in 0 until 20) {
            status = deviceStatus()
            if (status == 0x2001 || (status == null && i >= 2)) break
            Thread.sleep(100)
        }
        val reset = try { conn.setInterface(intf) } catch (t: Throwable) { false }
        Log.i(TAG, "PTP recover: status ${status?.let { "%04X".format(it) }}, setInterface -> $reset")
        clearHalts(resetTransactionId = false)
        var drained = 0
        while (drained < 8 && conn.bulkTransfer(epIn, readBuf, minOf(readBuf.size, 16384), 150) > 0) drained++
        Log.i(TAG, "PTP recover: drained $drained transfer(s)")
    }

    @Synchronized
    fun deviceStatus(): Int? {
        val buf = ByteArray(12)
        val n = conn.controlTransfer(0xA1, 0x67, 0, intf.id, buf, buf.size, 1000)
        if (n < 4) { Log.i(TAG, "PTP get device status -> $n"); return null }
        val code = ((buf[3].toInt() and 0xFF) shl 8) or (buf[2].toInt() and 0xFF)
        Log.i(TAG, "PTP get device status -> $n bytes, code %04X".format(code))
        return code
    }

    private var released = false

    fun abandon() { closed = true }

    @Synchronized
    override fun close() {
        closed = true
        if (released) return
        released = true
        try { conn.releaseInterface(intf) } catch (_: Throwable) {}
        try { conn.close() } catch (_: Throwable) {}
    }

    private class Start(val type: Int, val code: Int, val length: Long, val first: ByteArray, val got: Int)

    private fun container(type: Int, code: Int, tid: Int, params: IntArray, payload: ByteArray?): ByteArray {
        val len = 12 + params.size * 4 + (payload?.size ?: 0)
        val b = ByteBuffer.allocate(len).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(len).putShort(type.toShort()).putShort(code.toShort()).putInt(tid)
        params.forEach { b.putInt(it) }
        payload?.let { b.put(it) }
        return b.array()
    }

    private fun send(bytes: ByteArray) {
        var off = 0
        var retried = false
        while (off < bytes.size) {
            val n = minOf(chunk, bytes.size - off)
            val sent = conn.bulkTransfer(epOut, bytes, off, n, 10_000)
            if (sent <= 0) {
                Log.w(TAG, "USB write returned $sent at $off of ${bytes.size} bytes")
                if (retried) throw ExplainedException(R.string.err_usb_write, "USB write failed (code $sent)", sent)
                retried = true
                conn.controlTransfer(0x02, 0x01, 0, epOut.address, null, 0, 1000)
                Thread.sleep(100)
                continue
            }
            off += sent
        }

        if (bytes.size % epOut.maxPacketSize.coerceAtLeast(1) == 0) conn.bulkTransfer(epOut, bytes, 0, 1000)
    }

    private var spill: ByteArray? = null

    private fun readContainerStart(timeoutMs: Int): Start {
        repeat(4) {
            val buf: ByteArray
            val n: Int
            val held = spill
            if (held != null) { spill = null; buf = held; n = held.size }
            else {
                val t0 = SystemClock.elapsedRealtime()
                n = conn.bulkTransfer(epIn, readBuf, minOf(readBuf.size, 16384), timeoutMs)
                buf = readBuf
                if (n < 0) Log.w(TAG, "USB read returned $n after ${SystemClock.elapsedRealtime() - t0} ms (timeout was $timeoutMs ms)")
            }
            if (n < 0) throw ExplainedException(R.string.err_usb_read, "USB read failed or timed out")
            if (n >= 12) {
                val b = ByteBuffer.wrap(buf, 0, n).order(ByteOrder.LITTLE_ENDIAN)
                val len = b.int.toLong() and 0xFFFFFFFFL
                val type = b.short.toInt() and 0xFFFF
                val code = b.short.toInt() and 0xFFFF

                if (len in 12 until n.toLong()) {
                    spill = buf.copyOfRange(len.toInt(), n)
                    return Start(type, code, len, buf.copyOf(len.toInt()), len.toInt())
                }
                return Start(type, code, len, buf.copyOf(n), n)
            }
        }
        throw ExplainedException(R.string.err_no_answer, "no answer from the camera")
    }

    private fun readDataRest(start: Start, timeoutMs: Int, maxData: Int): ByteArray {
        val size = dataSize(start.length, maxData)
        val out = try { ByteArray(size) } catch (e: OutOfMemoryError) {
            throw ExplainedException(R.string.err_memory, "the phone doesn't have enough free memory for a ${size shr 20} MB file", size shr 20)
        }
        var have = minOf(start.got - 12, out.size)
        System.arraycopy(start.first, 12, out, 0, have)
        var empty = 0
        while (have < out.size) {
            val remaining = out.size - have

            val want = minOf(READ_PIECE, ((remaining + packet - 1) / packet) * packet)
            val n = conn.bulkTransfer(epIn, readBuf, want, timeoutMs)
            if (n < 0) {
                Log.w(TAG, "USB read returned $n after $have of ${out.size} bytes (asked for $want)")
                throw ExplainedException(R.string.err_usb_download, "USB read failed during download")
            }
            if (n == 0) {
                if (++empty > 20) throw ExplainedException(R.string.err_stopped_sending, "the camera stopped sending data")
                continue
            }
            empty = 0
            val take = minOf(n, remaining)
            System.arraycopy(readBuf, 0, out, have, take)
            have += take
            if (n > take) spill = readBuf.copyOfRange(take, n)
        }
        return out
    }

    companion object {
        fun findInterface(device: UsbDevice): UsbInterface? {
            val all = (0 until device.interfaceCount).map { device.getInterface(it) }
            return all.firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_STILL_IMAGE }
                ?: all.firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_VENDOR_SPEC && hasBulkPair(it) && device.vendorId in KNOWN_VENDORS }
                ?: all.firstOrNull { device.vendorId in KNOWN_VENDORS && looksLikePtp(it) }
        }

        private fun looksLikePtp(i: UsbInterface): Boolean {
            if (i.interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE) return false
            val eps = (0 until i.endpointCount).map { i.getEndpoint(it) }
            return eps.any { it.type == UsbConstants.USB_ENDPOINT_XFER_BULK && it.direction == UsbConstants.USB_DIR_IN } &&
                eps.any { it.type == UsbConstants.USB_ENDPOINT_XFER_BULK && it.direction == UsbConstants.USB_DIR_OUT } &&
                eps.any { it.type == UsbConstants.USB_ENDPOINT_XFER_INT && it.direction == UsbConstants.USB_DIR_IN }
        }

        private const val LOG_FORMAT = "%1\$s (%2\$s, class %3\$d, interfaces %4\$s)"

        fun describe(device: UsbDevice, format: String = LOG_FORMAT): String {
            val classes = (0 until device.interfaceCount).joinToString("/") { device.getInterface(it).interfaceClass.toString() }
            return format.format(device.productName ?: "USB", "%04X:%04X".format(device.vendorId, device.productId),
                device.deviceClass, classes.ifEmpty { "–" })
        }

        fun isPtpCamera(device: UsbDevice) = findInterface(device) != null

        fun open(usb: UsbManager, device: UsbDevice, level: Int = 0): PtpConnection {
            val intf = findInterface(device) ?: throw ExplainedException(R.string.err_no_ptp, "no PTP interface")
            var epIn: UsbEndpoint? = null; var epOut: UsbEndpoint? = null; var epEv: UsbEndpoint? = null
            for (i in 0 until intf.endpointCount) {
                val e = intf.getEndpoint(i)
                when {
                    e.type == UsbConstants.USB_ENDPOINT_XFER_BULK && e.direction == UsbConstants.USB_DIR_IN -> epIn = epIn ?: e
                    e.type == UsbConstants.USB_ENDPOINT_XFER_BULK && e.direction == UsbConstants.USB_DIR_OUT -> epOut = epOut ?: e
                    e.type == UsbConstants.USB_ENDPOINT_XFER_INT && e.direction == UsbConstants.USB_DIR_IN -> epEv = epEv ?: e
                }
            }
            if (epIn == null || epOut == null) throw ExplainedException(R.string.err_no_endpoints, "camera's USB interface has no data endpoints")
            Log.i(TAG, "USB device: " + dump(device))
            val conn = usb.openDevice(device) ?: throw ExplainedException(R.string.err_open_usb, "couldn't open the USB device")
            Log.i(TAG, "PTP open level $level: openDevice ok, fd ${conn.fileDescriptor}")
            if (level >= 2 && device.configurationCount > 0) {
                val ok = try { conn.setConfiguration(device.getConfiguration(0)) } catch (t: Throwable) { Log.w(TAG, "setConfiguration threw", t); false }
                Log.i(TAG, "PTP setConfiguration -> $ok")
                Thread.sleep(500)
            }
            val claimed = conn.claimInterface(intf, true)
            Log.i(TAG, "PTP claimInterface(force) -> $claimed")
            if (!claimed) {
                conn.close()
                throw ExplainedException(R.string.err_other_app, "another app is using the camera")
            }
            val c = PtpConnection(device, conn, intf, epIn, epOut, epEv)
            if (level >= 1) {
                val set = try { conn.setInterface(intf) } catch (t: Throwable) { false }
                Log.i(TAG, "PTP setInterface -> $set")
                c.clearHalts()
                c.deviceStatus()
            }
            Log.i(TAG, "PTP open ${device.productName} in=${epIn.maxPacketSize} out=${epOut.maxPacketSize} ev=${epEv != null}")
            return c
        }

        private fun hasBulkPair(i: UsbInterface) = (0 until i.endpointCount).map { i.getEndpoint(it) }
            .count { it.type == UsbConstants.USB_ENDPOINT_XFER_BULK } >= 2

        private const val READ_PIECE = 16384

        const val MAX_DATA = 32 shl 20

        fun dataSize(containerLength: Long, maxData: Int): Int {
            val total = (containerLength - 12).coerceAtLeast(0)
            if (total > maxData) throw ExplainedException(R.string.err_too_much_data, "the camera sent ${total shr 20} MB where at most ${maxData shr 20} MB was expected", total shr 20, maxData shr 20)
            return total.toInt()
        }

        fun downloadLimit(maxHeap: Long = Runtime.getRuntime().maxMemory()): Int =
            (maxHeap / 2).coerceIn(MAX_DATA.toLong(), Int.MAX_VALUE - 64L).toInt()

        private val QUIET_OPS = setOf(0x9203, 0x9153, 0x90C7, 0x9116, 0x90C8, 0x9209)

        fun dump(device: UsbDevice): String = buildString {
            append(describe(device))
            for (i in 0 until device.interfaceCount) {
                val intf = device.getInterface(i)
                append("\n  interface ${intf.id} class ${intf.interfaceClass}/${intf.interfaceSubclass}/${intf.interfaceProtocol}")
                for (e in 0 until intf.endpointCount) {
                    val ep = intf.getEndpoint(e)
                    val kind = when (ep.type) { UsbConstants.USB_ENDPOINT_XFER_BULK -> "bulk"; UsbConstants.USB_ENDPOINT_XFER_INT -> "interrupt"; else -> "type ${ep.type}" }
                    val dir = if (ep.direction == UsbConstants.USB_DIR_IN) "in" else "out"
                    append("\n    endpoint 0x%02X %s %s max %d".format(ep.address, kind, dir, ep.maxPacketSize))
                }
            }
        }

        val KNOWN_VENDORS = setOf(Ptp.VENDOR_CANON, Ptp.VENDOR_NIKON, Ptp.VENDOR_SONY, Ptp.VENDOR_FUJI,
            Ptp.VENDOR_PANASONIC, Ptp.VENDOR_OLYMPUS, Ptp.VENDOR_PENTAX, Ptp.VENDOR_LEICA, Ptp.VENDOR_OMSYSTEM,
            Ptp.VENDOR_PENTAX_OLD, Ptp.VENDOR_RICOH)
    }
}
