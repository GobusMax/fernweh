package net.fernweh.core.track

import net.fernweh.core.geo.Geo
import net.fernweh.core.geo.LatLonBox
import net.fernweh.core.gpx.GpxPoint
import kotlin.math.max
import kotlin.math.min

/**
 * Summary numbers of a track. Ascent and descent count only climbs and drops of at least
 * [ASCENT_THRESHOLD_M] from the last turning point (hysteresis), which suppresses GPS noise;
 * apps disagree on totals mostly because of this choice.
 */
data class TrackStats(
    val distanceM: Double,
    val ascentM: Double?,
    val descentM: Double?,
    val durationMs: Long?,
    val startedAt: Long?,
    val pointCount: Int,
    val box: LatLonBox?,
) {
    companion object {
        const val ASCENT_THRESHOLD_M = 5.0

        fun of(parts: List<List<GpxPoint>>): TrackStats {
            val acc = Accumulator()
            for (part in parts) acc.part(part)
            return acc.result()
        }
    }

    private class Accumulator {
        var distance = 0.0
        var up = 0.0
        var down = 0.0
        var anyEle = false
        var first: Long? = null
        var last: Long? = null
        var count = 0
        var minLat = Double.MAX_VALUE
        var minLon = Double.MAX_VALUE
        var maxLat = -Double.MAX_VALUE
        var maxLon = -Double.MAX_VALUE

        fun part(points: List<GpxPoint>) {
            var ref: Double? = null
            for ((i, p) in points.withIndex()) {
                count++
                minLat = min(minLat, p.lat)
                maxLat = max(maxLat, p.lat)
                minLon = min(minLon, p.lon)
                maxLon = max(maxLon, p.lon)
                if (i > 0) distance += Geo.distance(points[i - 1].lat, points[i - 1].lon, p.lat, p.lon)
                p.time?.let(::time)
                p.ele?.let { ref = climb(ref, it) }
            }
        }

        private fun time(t: Long) {
            if (first == null) first = t
            last = t
        }

        /** Hysteresis: a climb or drop counts once it reaches the threshold; returns the new reference. */
        private fun climb(ref: Double?, e: Double): Double {
            anyEle = true
            return when {
                ref == null -> e
                e - ref >= ASCENT_THRESHOLD_M -> e.also { up += e - ref }
                ref - e >= ASCENT_THRESHOLD_M -> e.also { down += ref - e }
                else -> ref
            }
        }

        fun result(): TrackStats {
            val duration = first?.let { f -> last?.let { l -> (l - f).takeIf { it > 0 } } }
            return TrackStats(
                distanceM = distance,
                ascentM = up.takeIf { anyEle },
                descentM = down.takeIf { anyEle },
                durationMs = duration,
                startedAt = first,
                pointCount = count,
                box = if (count > 0) LatLonBox(minLat, minLon, maxLat, maxLon) else null,
            )
        }
    }
}
