package net.fernweh.data

import androidx.room3.RoomRawQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import net.fernweh.core.pace.PacePreset
import net.fernweh.core.geo.LatLon
import net.fernweh.core.geo.Simplify
import net.fernweh.core.gpx.GpxPoint
import net.fernweh.core.gpx.GpxWaypoint
import net.fernweh.core.track.Profile

/** Simplification of library lines on the map: below a pixel where whole trails are in view. */
const val MAP_TOLERANCE_M = 10.0

// What the map and the trail page read from the library.

/**
 * Every trail as lines for the map, simplified to [MAP_TOLERANCE_M] (the selected trail is
 * drawn from [details] in full). Re-emits when the library changes; decoding runs off the
 * main thread.
 */
fun Library.trailLines(): Flow<List<TrailLine>> =
    dao.observe(RoomRawQuery("SELECT trail.* FROM trail WHERE trail.deleted_at IS NULL ORDER BY trail.created_at"))
        .map { rows ->
            withContext(Dispatchers.Default) {
                rows.mapNotNull { trail ->
                    val geometry = dao.geometry(trail.id) ?: return@mapNotNull null
                    val lines = StoredDocument.decode(geometry).displayParts
                        .map { part -> Simplify.rdp(part.map { LatLon(it.lat, it.lon) }, MAP_TOLERANCE_M) }
                    TrailLine(trail.uuid, trail.name, lines)
                }
            }
        }

/** What the trail page shows; null for unknown or deleted trails. */
suspend fun Library.details(id: String): TrailDetails? {
    val trail = dao.trail(id) ?: return null
    val geometry = dao.geometry(trail.id) ?: return null
    val parts = withContext(Dispatchers.Default) { StoredDocument.decode(geometry).displayParts }
    return TrailDetails(
        summary = trail.summary(),
        description = trail.description.ifBlank { null },
        lines = parts.map { part -> part.map { LatLon(it.lat, it.lon) } },
        profile = Profile.of(parts),
        waypoints = dao.waypoints(trail.id).map { it.toGpx() },
    )
}

/** One trail's summary, following renames; null once it is deleted. */
fun Library.summary(id: String): Flow<TrailSummary?> =
    dao.observe(RoomRawQuery("SELECT trail.* FROM trail WHERE trail.uuid = ? AND trail.deleted_at IS NULL") { it.bindText(1, id) })
        .map { rows -> rows.firstOrNull()?.summary() }

/** Summaries of [ids], in that order, skipping unknown or deleted ones. */
suspend fun Library.summaries(ids: List<String>): List<TrailSummary> = ids.mapNotNull { dao.trail(it)?.summary() }

internal fun WaypointEntity.toGpx() = GpxWaypoint(
    GpxPoint(lat, lon, ele, time, rest?.let { StoredDocument.json.decodeFromString(Raw.serializer(), it).toRaw() }),
    name, description, symbol, type,
)

internal fun TrailEntity.summary() = TrailSummary(
    uuid, name, Origin.valueOf(origin), createdAt, startedAt, distanceM, ascentM, descentM, durationMs,
    pace = PacePreset.entries.firstOrNull { it.name == pace },
)
