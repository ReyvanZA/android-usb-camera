package com.greenlight.usbcam.ptp

import java.nio.ByteBuffer
import java.nio.ByteOrder

object CanonEvents {
    class Parsed(val values: Map<Int, Long>, val lists: Map<Int, List<Long>>, val objects: List<NewObject>)

    fun parse(data: ByteArray): Parsed {
        val values = mutableMapOf<Int, Long>()
        val lists = mutableMapOf<Int, List<Long>>()
        val objects = mutableListOf<NewObject>()
        val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        var off = 0
        while (off + 8 <= data.size) {
            val size = b.getInt(off)
            val type = b.getInt(off + 4)
            if (size < 8 || type == 0 || size > data.size - off) break
            when (type) {
                CanonDriver.EV_PropValueChanged -> if (size >= 16) {
                    values[b.getInt(off + 8)] = b.getInt(off + 12).toLong() and 0xFFFFFFFFL
                }
                CanonDriver.EV_AvailListChanged -> if (size >= 20) {
                    val prop = b.getInt(off + 8)
                    val count = b.getInt(off + 16)
                    val elem = if (count > 0) (size - 20) / count else 4
                    if (count in 0..500 && elem in setOf(1, 2, 4)) {
                        lists[prop] = List(count) { i ->
                            val p = off + 20 + i * elem
                            when (elem) {
                                1 -> data[p].toLong() and 0xFF
                                2 -> b.getShort(p).toLong() and 0xFFFF
                                else -> b.getInt(p).toLong() and 0xFFFFFFFFL
                            }
                        }
                    }
                }
                CanonDriver.EV_ObjectAddedEx, CanonDriver.EV_ObjectAddedEx64 -> if (size >= 0x14) {
                    val handle = b.getInt(off + 8)
                    val format = b.getShort(off + 0x10).toInt() and 0xFFFF
                    val nameAt = off + if (type == CanonDriver.EV_ObjectAddedEx) 0x28 else 0x2C
                    val name = if (nameAt < off + size) asciiz(data, nameAt, off + size) else null
                    if (format != Ptp.OFC_Association) {
                        objects += NewObject(handle, name, format == Ptp.OFC_EXIF_JPEG || name?.endsWith(".JPG", true) == true)
                    }
                }
            }
            off += size
        }
        return Parsed(values, lists, objects)
    }

    private fun asciiz(d: ByteArray, from: Int, to: Int): String? {
        var e = from
        while (e < to && d[e] != 0.toByte()) e++
        return String(d, from, e - from, Charsets.US_ASCII).takeIf { it.isNotBlank() }
    }
}
