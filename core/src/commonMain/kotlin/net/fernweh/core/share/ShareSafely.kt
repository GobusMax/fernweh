package net.fernweh.core.share

import net.fernweh.core.geo.Geo
import net.fernweh.core.gpx.GpxDocument
import net.fernweh.core.gpx.GpxMetadata
import net.fernweh.core.gpx.GpxPoint
import net.fernweh.core.gpx.GpxSegment
import kotlin.random.Random

/**
 * A copy of a track that is safer to share. Every point within a circle of random radius around
 * each track's start and end (often home) is removed, wherever along the track it lies, and
 * segments are split there; way points inside the circles go too. Timestamps, sensor data,
 * extensions, author and device details are removed. Distances and totals shown with it must be
 * recomputed from the result: totals of the full track give the hidden part away (Dhondt et al.,
 * CCS 2022, recovered 85 % of Strava privacy zones that way).
 */
object ShareSafely {
    const val TRIM_M = 300.0
    const val JITTER_M = 200.0

    /** The safe copy, or null when nothing is left after trimming. */
    fun apply(doc: GpxDocument, random: Random = Random.Default): GpxDocument? {
        val hidden = mutableListOf<Pair<GpxPoint, Double>>()
        val tracks = doc.tracks.map { track ->
            val points = track.segments.flatMap { it.points }
            if (points.isEmpty()) return@map track.copy(segments = emptyList(), rest = null)
            val start = points.first() to TRIM_M + random.nextDouble() * JITTER_M
            val end = points.last() to TRIM_M + random.nextDouble() * JITTER_M
            hidden += start
            hidden += end
            val segments = track.segments.flatMap { segment ->
                segment.points.runsOutside(listOf(start, end)).filter { it.size >= 2 }.map { run -> GpxSegment(run.map { it.bare() }) }
            }
            track.copy(segments = segments, rest = null)
        }
        if (tracks.all { it.segments.isEmpty() } && doc.routes.isEmpty()) return null
        val waypoints = doc.waypoints
            .filter { w -> hidden.none { (p, r) -> Geo.distance(p.lat, p.lon, w.point.lat, w.point.lon) <= r } }
            .map { it.copy(point = it.point.bare()) }
        return GpxDocument(
            creator = "Fernweh",
            metadata = doc.metadata?.name?.let { GpxMetadata(name = it) },
            waypoints = waypoints,
            routes = doc.routes.map { r -> r.copy(points = r.points.map { it.bare() }, rest = null) },
            tracks = tracks.filter { it.segments.isNotEmpty() },
        )
    }

    private fun GpxPoint.bare() = GpxPoint(lat, lon, ele)

    /** Consecutive runs of points outside all [circles] (centre, radius in metres). */
    private fun List<GpxPoint>.runsOutside(circles: List<Pair<GpxPoint, Double>>): List<List<GpxPoint>> {
        val runs = mutableListOf<MutableList<GpxPoint>>()
        var current: MutableList<GpxPoint>? = null
        for (p in this) {
            val inside = circles.any { (c, r) -> Geo.distance(c.lat, c.lon, p.lat, p.lon) <= r }
            if (inside) {
                current = null
            } else {
                if (current == null) current = mutableListOf<GpxPoint>().also { runs += it }
                current += p
            }
        }
        return runs
    }
}
