package net.fernweh.plugins.ridgelight

import net.fernweh.plugin.api.SnapshotPoint
import net.ridgelight.core.geo.Geo

/**
 * Between the engine's distances along a route and the trail's. The engine counts the straight line
 * across a gap between track parts and drops near-duplicate points (as `Route.ofSegments`); the
 * trail's distance leaves gaps out. Stretches are mapped point by point.
 */
internal class DistanceMap private constructor(private val engine: DoubleArray, private val trail: DoubleArray) {
    fun trailDistance(engineDistance: Double): Double {
        if (engine.isEmpty()) return 0.0
        if (engineDistance <= engine.first()) return trail.first()
        if (engineDistance >= engine.last()) return trail.last()
        var lo = 0
        var hi = engine.size - 1
        while (hi - lo > 1) {
            val m = (lo + hi) ushr 1
            if (engine[m] <= engineDistance) lo = m else hi = m
        }
        val span = engine[hi] - engine[lo]
        val f = if (span > 0) (engineDistance - engine[lo]) / span else 0.0
        return trail[lo] + f * (trail[hi] - trail[lo])
    }

    /** The engine's distance at [trailDistance]; at a gap between parts, where the part before it ends. */
    fun engineDistance(trailDistance: Double): Double {
        if (trail.isEmpty()) return 0.0
        if (trailDistance <= trail.first()) return engine.first()
        if (trailDistance >= trail.last()) return engine.last()
        var lo = 0
        var hi = trail.size - 1
        while (hi - lo > 1) {
            val m = (lo + hi) ushr 1
            if (trail[m] < trailDistance) lo = m else hi = m
        }
        val span = trail[hi] - trail[lo]
        val f = if (span > 0) (trailDistance - trail[lo]) / span else 0.0
        return engine[lo] + f * (engine[hi] - engine[lo])
    }

    /** Where the trail starts and ends, in its own distances. */
    val trailStart: Double get() = trail.firstOrNull() ?: 0.0
    val trailEnd: Double get() = trail.lastOrNull() ?: 0.0

    companion object {
        private const val DUPLICATE_M = 0.5

        fun of(points: List<SnapshotPoint>): DistanceMap {
            val ordered = points.groupBy { it.part }.entries.sortedBy { it.key }.flatMap { it.value }
            val engine = ArrayList<Double>()
            val trail = ArrayList<Double>()
            var total = 0.0
            var last: SnapshotPoint? = null
            for (p in ordered) {
                if (last != null) {
                    val d = Geo.distance(last.lat, last.lon, p.lat, p.lon)
                    if (d < DUPLICATE_M) continue
                    total += d
                }
                engine += total
                trail += p.distanceM
                last = p
            }
            return DistanceMap(engine.toDoubleArray(), trail.toDoubleArray())
        }
    }
}
