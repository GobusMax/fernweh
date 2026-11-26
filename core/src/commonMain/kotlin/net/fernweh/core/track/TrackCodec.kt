@file:Suppress("MagicNumber") // bit layouts of a binary format: the numbers are the format

package net.fernweh.core.track

import net.fernweh.core.gpx.GpxPoint
import kotlin.math.roundToLong

/**
 * Compact, immutable encoding of point lists ("parts"), as stored in the database. Version 1:
 * coordinates in 1e-7 degrees, elevation in centimetres, time in milliseconds, each as a
 * zig-zag varint delta from the previous present value; one flag byte per point says which of
 * elevation and time are present. Kept XML of points is stored separately.
 */
object TrackCodec {
    const val VERSION: Byte = 1
    private const val COORD = 1e7
    private const val CM = 100.0
    private const val HAS_ELE = 1
    private const val HAS_TIME = 2

    fun encode(parts: List<List<GpxPoint>>): ByteArray {
        val out = ByteSink()
        out.byte(VERSION.toInt())
        out.varint(parts.size.toLong())
        var lat = 0L
        var lon = 0L
        var ele = 0L
        var time = 0L
        for (part in parts) {
            out.varint(part.size.toLong())
            for (p in part) {
                val flags = (if (p.ele != null) HAS_ELE else 0) or (if (p.time != null) HAS_TIME else 0)
                out.byte(flags)
                val la = (p.lat * COORD).roundToLong()
                val lo = (p.lon * COORD).roundToLong()
                out.zigzag(la - lat).also { lat = la }
                out.zigzag(lo - lon).also { lon = lo }
                p.ele?.let { e -> val v = (e * CM).roundToLong(); out.zigzag(v - ele); ele = v }
                p.time?.let { t -> out.zigzag(t - time); time = t }
            }
        }
        return out.toByteArray()
    }

    fun decode(bytes: ByteArray): List<List<GpxPoint>> {
        val src = ByteSource(bytes)
        val version = src.byte()
        require(version == VERSION.toInt()) { "Unknown track encoding version $version" }
        var lat = 0L
        var lon = 0L
        var ele = 0L
        var time = 0L
        return List(src.varint().toInt()) {
            List(src.varint().toInt()) {
                val flags = src.byte()
                lat += src.zigzag()
                lon += src.zigzag()
                val e = if (flags and HAS_ELE != 0) { ele += src.zigzag(); ele / CM } else null
                val t = if (flags and HAS_TIME != 0) { time += src.zigzag(); time } else null
                GpxPoint(lat / COORD, lon / COORD, e, t)
            }
        }
    }

    private class ByteSink {
        private var buf = ByteArray(256)
        private var size = 0
        fun byte(b: Int) {
            if (size == buf.size) buf = buf.copyOf(buf.size * 2)
            buf[size++] = b.toByte()
        }
        fun varint(v: Long) {
            var x = v
            while (x and 0x7FL.inv() != 0L) {
                byte(((x and 0x7F) or 0x80).toInt())
                x = x ushr 7
            }
            byte(x.toInt())
        }
        fun zigzag(v: Long) = varint((v shl 1) xor (v shr 63))
        fun toByteArray() = buf.copyOf(size)
    }

    private class ByteSource(private val buf: ByteArray) {
        private var pos = 0
        fun byte(): Int = buf[pos++].toInt() and 0xFF
        fun varint(): Long {
            var shift = 0
            var result = 0L
            while (true) {
                val b = byte()
                result = result or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) return result
                shift += 7
            }
        }
        fun zigzag(): Long = varint().let { (it ushr 1) xor -(it and 1) }
    }
}
