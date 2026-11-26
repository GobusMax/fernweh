package net.fernweh.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import net.fernweh.core.gpx.GpxDocument
import net.fernweh.core.gpx.GpxMetadata
import net.fernweh.core.gpx.GpxPoint
import net.fernweh.core.gpx.GpxRoute
import net.fernweh.core.gpx.GpxSegment
import net.fernweh.core.gpx.GpxTrack
import net.fernweh.core.gpx.RawXml
import net.fernweh.core.track.TrackCodec

/**
 * How a GPX document is stored: its points as encoded "parts" (each track segment, then each
 * route), the kept XML of individual points, and a JSON skeleton of everything else. Way points
 * are rows of their own. [fromParts] rebuilds the same document.
 */
internal class StoredDocument(val parts: List<List<GpxPoint>>, val pointRests: List<PointRest>, val skeleton: Skeleton) {

    /** The parts a map or statistics should use: the tracks, or the routes when there are none. */
    val displayParts: List<List<GpxPoint>>
        get() {
            val trackParts = skeleton.tracks.flatMap { t -> t.segments.map { parts[it.part] } }.filter { it.isNotEmpty() }
            return trackParts.ifEmpty { skeleton.routes.map { parts[it.part] }.filter { it.isNotEmpty() } }
        }

    fun encodeParts(): ByteArray = TrackCodec.encode(parts)

    fun encodeRests(): String? =
        pointRests.takeIf { it.isNotEmpty() }?.let { json.encodeToString(ListSerializer(PointRest.serializer()), it) }

    fun encodeSkeleton(): String = json.encodeToString(Skeleton.serializer(), skeleton)

    fun toDocument(waypoints: List<net.fernweh.core.gpx.GpxWaypoint>): GpxDocument {
        val rests = pointRests.associateBy { it.part to it.index }
        fun part(i: Int) = parts[i].mapIndexed { index, p -> rests[i to index]?.let { p.copy(rest = it.raw.toRaw()) } ?: p }
        return GpxDocument(
            creator = skeleton.creator,
            metadata = skeleton.metadata?.let { GpxMetadata(it.name, it.desc, it.rest?.toRaw()) },
            waypoints = waypoints,
            routes = skeleton.routes.map { GpxRoute(it.name, it.desc, it.type, part(it.part), it.rest?.toRaw()) },
            tracks = skeleton.tracks.map { t ->
                GpxTrack(t.name, t.desc, t.type, t.segments.map { GpxSegment(part(it.part), it.rest?.toRaw()) }, t.rest?.toRaw())
            },
            namespaces = skeleton.namespaces,
            schemaLocation = skeleton.schemaLocation,
            rest = skeleton.rest?.toRaw(),
        )
    }

    companion object {
        val json = Json { ignoreUnknownKeys = true }

        fun of(doc: GpxDocument): StoredDocument {
            val parts = mutableListOf<List<GpxPoint>>()
            val rests = mutableListOf<PointRest>()
            fun add(points: List<GpxPoint>): Int {
                val index = parts.size
                points.forEachIndexed { i, p -> p.rest?.let { rests += PointRest(index, i, Raw.of(it)) } }
                parts += points.map { it.copy(rest = null) }
                return index
            }
            val tracks = doc.tracks.map { t ->
                val segments = t.segments.map { SegmentSkeleton(add(it.points), it.rest?.let(Raw::of)) }
                TrackSkeleton(t.name, t.desc, t.type, t.rest?.let(Raw::of), segments)
            }
            val routes = doc.routes.map { RouteSkeleton(it.name, it.desc, it.type, it.rest?.let(Raw::of), add(it.points)) }
            val skeleton = Skeleton(
                creator = doc.creator,
                namespaces = doc.namespaces,
                schemaLocation = doc.schemaLocation,
                metadata = doc.metadata?.let { MetadataSkeleton(it.name, it.desc, it.rest?.let(Raw::of)) },
                tracks = tracks,
                routes = routes,
                rest = doc.rest?.let(Raw::of),
            )
            return StoredDocument(parts, rests, skeleton)
        }

        fun decode(geometry: GeometryEntity): StoredDocument = StoredDocument(
            TrackCodec.decode(geometry.parts),
            geometry.pointRests?.let { json.decodeFromString(ListSerializer(PointRest.serializer()), it) }.orEmpty(),
            json.decodeFromString(Skeleton.serializer(), geometry.document),
        )
    }
}

@Serializable
internal data class Raw(val xml: String, val ns: Map<String, String> = emptyMap()) {
    fun toRaw() = RawXml(xml, ns)

    companion object {
        fun of(raw: RawXml) = Raw(raw.xml, raw.namespaces)
    }
}

@Serializable
internal data class PointRest(val part: Int, val index: Int, val raw: Raw)

@Serializable
internal data class MetadataSkeleton(val name: String? = null, val desc: String? = null, val rest: Raw? = null)

@Serializable
internal data class SegmentSkeleton(val part: Int, val rest: Raw? = null)

@Serializable
internal data class TrackSkeleton(
    val name: String? = null,
    val desc: String? = null,
    val type: String? = null,
    val rest: Raw? = null,
    val segments: List<SegmentSkeleton> = emptyList(),
)

@Serializable
internal data class RouteSkeleton(
    val name: String? = null,
    val desc: String? = null,
    val type: String? = null,
    val rest: Raw? = null,
    val part: Int,
)

@Serializable
internal data class Skeleton(
    val creator: String? = null,
    val namespaces: Map<String, String> = emptyMap(),
    val schemaLocation: String? = null,
    val metadata: MetadataSkeleton? = null,
    val tracks: List<TrackSkeleton> = emptyList(),
    val routes: List<RouteSkeleton> = emptyList(),
    val rest: Raw? = null,
)
