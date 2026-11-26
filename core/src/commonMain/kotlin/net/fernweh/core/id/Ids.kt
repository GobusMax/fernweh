@file:Suppress("MagicNumber") // bit layouts of a binary format: the numbers are the format

package net.fernweh.core.id

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

/** UUID version 7: time-ordered (48-bit milliseconds), generated on the device. */
object Uuid7 {
    fun next(nowMillis: Long, random: Random = Random.Default): String {
        val bytes = random.nextBytes(16)
        for (i in 0 until 6) bytes[i] = (nowMillis ushr (8 * (5 - i))).toByte()
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x70).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
        val hex = bytes.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20)}"
    }
}

/**
 * Hybrid logical clock: milliseconds shifted left by 16 bits plus a counter, so every write gets a
 * strictly increasing stamp even when the wall clock stalls or steps back (docs/adr/0003).
 */
class HybridClock(private val now: () -> Long) {
    private val lock = Mutex()
    private var last = 0L

    suspend fun next(): Long = lock.withLock {
        val physical = now() shl COUNTER_BITS
        last = if (physical > last) physical else last + 1
        last
    }

    companion object {
        const val COUNTER_BITS = 16
        fun millisOf(stamp: Long): Long = stamp ushr COUNTER_BITS
    }
}
