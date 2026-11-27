package net.fernweh.core.gpx

import net.fernweh.core.geo.LatLon

/**
 * XML kept as written: one or more elements, and the namespace declarations (prefix to URI) their
 * prefixes need. Everything in a GPX file that the app does not model lives here, so it can be
 * written back unchanged.
 */
data class RawXml(val xml: String, val namespaces: Map<String, String> = emptyMap()) {
    operator fun plus(other: RawXml) = RawXml(xml + other.xml, namespaces + other.namespaces)
}

/** A track, route or way point position. [time] is epoch milliseconds; [rest] holds its other children verbatim. */
data class GpxPoint(
    val lat: Double,
    val lon: Double,
    val ele: Double? = null,
    val time: Long? = null,
    val rest: RawXml? = null,
)

data class GpxWaypoint(
    val point: GpxPoint,
    val name: String? = null,
    val desc: String? = null,
    val sym: String? = null,
    val type: String? = null,
)

data class GpxSegment(val points: List<GpxPoint>, val rest: RawXml? = null)

/** [rest] holds the track's children other than name, desc, type and segments (links, extensions…). */
data class GpxTrack(
    val name: String? = null,
    val desc: String? = null,
    val type: String? = null,
    val segments: List<GpxSegment> = emptyList(),
    val rest: RawXml? = null,
)

data class GpxRoute(
    val name: String? = null,
    val desc: String? = null,
    val type: String? = null,
    val points: List<GpxPoint> = emptyList(),
    val rest: RawXml? = null,
)

/** [rest] holds author, copyright, links, time, keywords, bounds and extensions verbatim. */
data class GpxMetadata(val name: String? = null, val desc: String? = null, val rest: RawXml? = null)

/**
 * A GPX document. Known elements are modelled; everything else is kept as [RawXml]. [namespaces]
 * are the prefixed namespace declarations of the root element, [rest] its other children
 * (usually `<extensions>`).
 */
data class GpxDocument(
    val creator: String? = null,
    val metadata: GpxMetadata? = null,
    val waypoints: List<GpxWaypoint> = emptyList(),
    val routes: List<GpxRoute> = emptyList(),
    val tracks: List<GpxTrack> = emptyList(),
    val namespaces: Map<String, String> = emptyMap(),
    val schemaLocation: String? = null,
    val rest: RawXml? = null,
) {
    /** The best name the file gives itself. */
    val title: String? get() = (listOfNotNull(metadata?.name) + tracks.mapNotNull { it.name } + routes.mapNotNull { it.name })
        .firstOrNull { it.isNotBlank() }?.trim()

    /**
     * The document's geometry as separate lines: each track segment and route, and each waypoint
     * as a line of one point. Segments are not joined, so a gap between them stays a gap.
     */
    fun lines(): List<List<LatLon>> =
        tracks.flatMap { t -> t.segments.map { s -> s.points.map { LatLon(it.lat, it.lon) } } } +
            routes.map { r -> r.points.map { LatLon(it.lat, it.lon) } } +
            waypoints.map { listOf(LatLon(it.point.lat, it.point.lon)) }
}

/** Why a file could not be read as GPX. */
class GpxException(val reason: Reason, message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause) {
    enum class Reason { NOT_GPX, BAD_COORDINATES, EMPTY }
}

object GpxNamespaces {
    const val GPX_1_1 = "http://www.topografix.com/GPX/1/1"
    const val GPX_1_0 = "http://www.topografix.com/GPX/1/0"
    const val XSI = "http://www.w3.org/2001/XMLSchema-instance"
}
