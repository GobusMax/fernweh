package net.fernweh.core.track

import net.fernweh.core.geo.Geo
import net.fernweh.core.gpx.GpxPoint
import kotlin.math.PI
import kotlin.math.cos

/** A point of a [Profile]: where it is, how far along the trail, and its elevation if known. */
data class ProfilePoint(val distanceM: Double, val lat: Double, val lon: Double, val ele: Double?, val part: Int)

/**
 * A trail as distance against elevation. Distance accumulates within parts only, as in
 * [TrackStats.distanceM]: the gap between two segments of a file is not walked, so the next part
 * starts where the previous one ended, and nothing interpolates across it.
 */
class Profile(val points: List<ProfilePoint>) {
    val lengthM: Double = points.lastOrNull()?.distanceM ?: 0.0

    val hasElevation: Boolean = points.any { it.ele != null }

    /** The point at [distanceM], interpolated within one part; at a part boundary, the end of the earlier part. */
    fun at(distanceM: Double): ProfilePoint {
        require(points.isNotEmpty()) { "Empty profile" }
        val d = distanceM.coerceIn(0.0, lengthM)
        val i = points.indexOfFirst { it.distanceM >= d }.let { if (it < 0) points.lastIndex else it }
        val b = points[i]
        if (i == 0 || b.distanceM == d) return points.firstOrNull { it.distanceM == d } ?: b
        val a = points[i - 1]
        if (a.part != b.part) return a
        val t = (d - a.distanceM) / (b.distanceM - a.distanceM)
        val ele = when {
            a.ele != null && b.ele != null -> a.ele + (b.ele - a.ele) * t
            else -> if (t < HALF) a.ele else b.ele
        }
        return ProfilePoint(d, a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t, ele, a.part)
    }

    /** How far along the trail the point nearest to [lat], [lon] lies (segments within parts only). */
    fun nearest(lat: Double, lon: Double): Double {
        require(points.isNotEmpty()) { "Empty profile" }
        val kx = METRES_PER_DEGREE * cos(lat * PI / DEGREES_HALF_TURN)
        var best = Double.MAX_VALUE
        var at = 0.0
        for (i in points.indices) {
            val b = points[i]
            val a = if (i > 0 && points[i - 1].part == b.part) points[i - 1] else b
            // Local plane in metres around the query point.
            val ax = (a.lon - lon) * kx
            val ay = (a.lat - lat) * METRES_PER_DEGREE
            val bx = (b.lon - lon) * kx
            val by = (b.lat - lat) * METRES_PER_DEGREE
            val dx = bx - ax
            val dy = by - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
            val px = ax + dx * t
            val py = ay + dy * t
            val dist2 = px * px + py * py
            if (dist2 < best) {
                best = dist2
                at = a.distanceM + (b.distanceM - a.distanceM) * t
            }
        }
        return at
    }

    companion object {
        private const val METRES_PER_DEGREE = 111_320.0
        private const val DEGREES_HALF_TURN = 180.0
        private const val HALF = 0.5

        fun of(parts: List<List<GpxPoint>>): Profile {
            val out = ArrayList<ProfilePoint>(parts.sumOf { it.size })
            var distance = 0.0
            for ((part, points) in parts.withIndex()) {
                for ((i, p) in points.withIndex()) {
                    if (i > 0) distance += Geo.distance(points[i - 1].lat, points[i - 1].lon, p.lat, p.lon)
                    out += ProfilePoint(distance, p.lat, p.lon, p.ele, part)
                }
            }
            return Profile(out)
        }
    }
}
