package net.fernweh.data

import androidx.room3.RoomRawQuery
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import net.fernweh.core.geo.LatLon
import net.fernweh.core.gpx.GpxDocument
import net.fernweh.core.gpx.GpxException
import net.fernweh.core.gpx.GpxMetadata
import net.fernweh.core.gpx.GpxReader
import net.fernweh.core.gpx.GpxWaypoint
import net.fernweh.core.gpx.GpxWriter
import net.fernweh.core.id.HybridClock
import net.fernweh.core.id.Uuid7
import net.fernweh.core.pace.PacePreset
import net.fernweh.core.share.ShareSafely
import net.fernweh.core.track.Profile
import net.fernweh.core.track.TrackCodec
import net.fernweh.core.track.TrackStats
import kotlin.random.Random

/** Where a trail came from. */
enum class Origin { IMPORT, RECORDING, PLAN }

enum class SortOrder { NEWEST, NAME, LONGEST, MOST_ASCENT }

data class TrailSummary(
    val id: String,
    val name: String,
    val origin: Origin,
    val createdAt: Long,
    val startedAt: Long?,
    val distanceM: Double,
    val ascentM: Double?,
    val descentM: Double?,
    val durationMs: Long?,
    /** The walking pace chosen for this trail; null: the default from the settings. */
    val pace: PacePreset? = null,
)

/** A trail as the map draws it: simplified lines, one per track segment (or route). */
data class TrailLine(val id: String, val name: String, val lines: List<List<LatLon>>)

/** A trail with everything its page shows. [lines] and [profile] are in full detail. */
data class TrailDetails(
    val summary: TrailSummary,
    val description: String?,
    val lines: List<List<LatLon>>,
    val profile: Profile,
    val waypoints: List<GpxWaypoint>,
)

enum class ImportProblem { NOT_GPX, BAD_COORDINATES, NO_POINTS, TOO_LARGE }

sealed interface ImportResult {
    data class Imported(val id: String, val name: String) : ImportResult
    data class AlreadyThere(val id: String, val name: String) : ImportResult
    data class Failed(val problem: ImportProblem) : ImportResult
}

sealed interface ExportResult {
    class Gpx(val fileName: String, val bytes: ByteArray) : ExportResult
    /** "Share safely" removed everything: the track lies within the hidden circles. */
    data object NothingLeft : ExportResult
    data object NotFound : ExportResult
}

/**
 * The user's trails on this device: the only way to read and change them. Imports keep the
 * original file unchanged (exports of unedited trails return it byte for byte); every change gets
 * a new hybrid-clock stamp and revision (docs/adr/0003-data-model.md).
 */
class Library(
    private val db: FernwehDatabase,
    private val blobs: BlobFiles,
    private val clock: HybridClock,
    private val now: () -> Long,
    private val random: Random = Random.Default,
) {
    internal val dao = db.trails()

    fun trails(query: String = "", sort: SortOrder = SortOrder.NEWEST): Flow<List<TrailSummary>> {
        val match = ftsQuery(query)
        val order = when (sort) {
            SortOrder.NEWEST -> "COALESCE(trail.started_at, trail.created_at) DESC"
            SortOrder.NAME -> "trail.name COLLATE NOCASE ASC"
            SortOrder.LONGEST -> "trail.distance_m DESC"
            SortOrder.MOST_ASCENT -> "COALESCE(trail.ascent_m, -1) DESC"
        }
        val sql = if (match == null) {
            "SELECT trail.* FROM trail WHERE trail.deleted_at IS NULL ORDER BY $order"
        } else {
            "SELECT trail.* FROM trail JOIN trail_fts ON trail.id = trail_fts.rowid " +
                "WHERE trail.deleted_at IS NULL AND trail_fts MATCH ? ORDER BY $order"
        }
        return dao.observe(RoomRawQuery(sql) { st -> if (match != null) st.bindText(1, match) })
            .map { rows -> rows.map { it.summary() } }
    }

    @Suppress("ReturnCount") // guard clauses, one per way an import can end early
    suspend fun import(bytes: ByteArray, fileName: String?, origin: Origin = Origin.IMPORT): ImportResult {
        if (bytes.size > MAX_IMPORT_BYTES) return ImportResult.Failed(ImportProblem.TOO_LARGE)
        val hash = sha256(bytes)
        dao.bySource(hash)?.let { return ImportResult.AlreadyThere(it.uuid, it.name) }
        val doc = try {
            GpxReader.read(bytes)
        } catch (e: GpxException) {
            return ImportResult.Failed(
                when (e.reason) {
                    GpxException.Reason.BAD_COORDINATES -> ImportProblem.BAD_COORDINATES
                    GpxException.Reason.EMPTY -> ImportProblem.NO_POINTS
                    GpxException.Reason.NOT_GPX -> ImportProblem.NOT_GPX
                },
            )
        }
        val stored = StoredDocument.of(doc)
        if (stored.displayParts.isEmpty() && doc.waypoints.isEmpty()) return ImportResult.Failed(ImportProblem.NO_POINTS)
        val name = doc.title ?: fileName?.substringBeforeLast('.')?.trim()?.takeIf { it.isNotEmpty() } ?: ""
        val uuid = add(stored, doc.waypoints, name, doc.metadata?.desc.orEmpty(), origin) {
            if (dao.sourceHashes().none { it == hash }) {
                blobs.write(blobPath(hash), bytes)
                dao.insert(SourceFileEntity(hash, fileName, bytes.size.toLong(), now()))
            }
            hash to fileName
        }
        return ImportResult.Imported(uuid, name)
    }

    /** The trail as a GPX document, rebuilt from storage. */
    suspend fun document(id: String): GpxDocument? {
        val trail = dao.trail(id) ?: return null
        val geometry = dao.geometry(trail.id) ?: return null
        return StoredDocument.decode(geometry).toDocument(dao.waypoints(trail.id).map { it.toGpx() })
    }

    /** Renames the trail; with [onlyIfNamed], only while it still has that name (an automatic name the user didn't change). */
    suspend fun rename(id: String, name: String, onlyIfNamed: String? = null) {
        if (onlyIfNamed != null && dao.trail(id)?.name != onlyIfNamed) return
        dao.rename(id, name.trim(), clock.next())
    }

    /** Walks this trail at [pace] from now on; null goes back to the default pace. */
    suspend fun setPace(id: String, pace: PacePreset?) {
        dao.setPace(id, pace?.name, clock.next())
    }

    suspend fun delete(id: String) {
        val trail = dao.trail(id) ?: return
        val stamp = clock.next()
        db.useWriterConnection { connection ->
            connection.immediateTransaction {
                dao.tombstone(id, stamp)
                dao.deleteGeometry(trail.id)
                dao.deleteWaypoints(trail.id)
                usePrepared("DELETE FROM trail_bbox WHERE id = ?") { it.bindLong(1, trail.id); it.step() }
                usePrepared("DELETE FROM plugin_data WHERE trail_uuid = ?") { it.bindText(1, trail.uuid); it.step() }
            }
        }
        trail.sourceHash?.let { hash ->
            if (dao.usesOfSource(hash) == 0) {
                dao.deleteSource(hash)
                blobs.delete(blobPath(hash))
            }
        }
    }

    /**
     * The trail as a GPX file. An unedited import is returned exactly as imported; [shareSafely]
     * writes the safe copy (docs: [ShareSafely]).
     */
    @Suppress("ReturnCount") // guard clauses: not found, original file, nothing left
    suspend fun export(id: String, shareSafely: Boolean): ExportResult {
        val trail = dao.trail(id) ?: return ExportResult.NotFound
        val fileName = fileNameOf(trail)
        if (!shareSafely && !trail.edited) {
            trail.sourceHash?.let { blobs.read(blobPath(it)) }?.let { return ExportResult.Gpx(fileName, it) }
        }
        val doc = document(id)?.withName(trail.name) ?: return ExportResult.NotFound
        val out = if (shareSafely) ShareSafely.apply(doc, random) ?: return ExportResult.NothingLeft else doc
        return ExportResult.Gpx(fileName, GpxWriter.write(out).encodeToByteArray())
    }

    /** Every trail as GPX (originals where unedited) plus an index, in one ZIP. */
    suspend fun exportAll(): ByteArray {
        val entries = mutableListOf<Pair<String, ByteArray>>()
        val index = mutableListOf<Map<String, String>>()
        val used = mutableSetOf<String>()
        for (trail in dao.all()) {
            val gpx = export(trail.uuid, shareSafely = false) as? ExportResult.Gpx ?: continue
            var path = "trails/${gpx.fileName}"
            var n = 2
            while (!used.add(path)) path = "trails/${gpx.fileName.removeSuffix(".gpx")} (${n++}).gpx"
            entries += path to gpx.bytes
            index += mapOf("id" to trail.uuid, "name" to trail.name, "origin" to trail.origin, "file" to path)
        }
        val json = StoredDocument.json.encodeToString(ListSerializer(MapSerializer(String.serializer(), String.serializer())), index)
        return zip(listOf("library.json" to json.encodeToByteArray()) + entries)
    }

    /** Removes every trail, way point, plugin datum and stored original from this device. */
    suspend fun deleteAll() {
        db.useWriterConnection { connection ->
            connection.immediateTransaction {
                for (table in listOf("waypoint", "trail_geometry", "trail", "plugin_data", "source_file", "trail_bbox")) {
                    usePrepared("DELETE FROM $table") { it.step() }
                }
            }
        }
        blobs.deleteAll()
    }

    /** Adds a trail in one transaction; [source] stores its original file, if any, and names it. */
    private suspend fun add(
        stored: StoredDocument,
        waypoints: List<GpxWaypoint>,
        name: String,
        description: String,
        origin: Origin,
        source: suspend () -> Pair<String, String?>?,
    ): String {
        val stats = TrackStats.of(stored.displayParts)
        val stamp = clock.next()
        val uuid = Uuid7.next(now(), random)
        db.useWriterConnection { connection ->
            connection.immediateTransaction {
                val (hash, fileName) = source() ?: (null to null)
                val rowId = dao.insert(
                    TrailEntity(
                        uuid = uuid, kind = "TRACK", origin = origin.name, name = name, description = description,
                        sourceHash = hash, sourceName = fileName, edited = false,
                        createdAt = now(), updatedAt = stamp, rev = 1, deletedAt = null,
                        distanceM = stats.distanceM, ascentM = stats.ascentM, descentM = stats.descentM,
                        durationMs = stats.durationMs, startedAt = stats.startedAt, pointCount = stats.pointCount,
                    ),
                )
                dao.insert(
                    GeometryEntity(rowId, TrackCodec.VERSION.toInt(), stored.encodeParts(), stored.encodeRests(), stored.encodeSkeleton()),
                )
                dao.insertWaypoints(waypoints.mapIndexed { i, w -> w.toEntity(rowId, i, stamp) })
                stats.box?.let { box ->
                    usePrepared("INSERT INTO trail_bbox (id, min_lat, max_lat, min_lon, max_lon) VALUES (?, ?, ?, ?, ?)") { st ->
                        st.bindLong(1, rowId)
                        st.bindDouble(2, box.minLat)
                        st.bindDouble(3, box.maxLat)
                        st.bindDouble(4, box.minLon)
                        st.bindDouble(5, box.maxLon)
                        st.step()
                    }
                }
            }
        }
        return uuid
    }

    private fun GpxWaypoint.toEntity(trailId: Long, position: Int, stamp: Long) = WaypointEntity(
        uuid = Uuid7.next(now(), random), trailId = trailId, position = position,
        lat = point.lat, lon = point.lon, ele = point.ele, time = point.time,
        name = name, description = desc, symbol = sym, type = type,
        rest = point.rest?.let { StoredDocument.json.encodeToString(Raw.serializer(), Raw.of(it)) },
        updatedAt = stamp, rev = 1, deletedAt = null,
    )

    private fun GpxDocument.withName(name: String): GpxDocument =
        if (name.isEmpty() || metadata?.name == name) this else copy(metadata = (metadata ?: GpxMetadata()).copy(name = name))

    private fun fileNameOf(trail: TrailEntity): String {
        val base = trail.name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ").trim().take(MAX_FILE_NAME).ifEmpty { "track" }
        return "$base.gpx"
    }

    private fun blobPath(hash: String) = "sha256/${hash.take(2)}/$hash"

    companion object {
        const val MAX_IMPORT_BYTES = 50 * 1024 * 1024
        private const val MAX_FILE_NAME = 80

        /** Each word as a prefix, all required: "lauter wen" finds "Lauterbrunnen–Wengen". */
        internal fun ftsQuery(query: String): String? =
            query.split(Regex("\\s+")).map { it.replace("\"", "") }.filter { it.isNotEmpty() }
                .takeIf { it.isNotEmpty() }?.joinToString(" ") { "\"$it\"*" }
    }
}
