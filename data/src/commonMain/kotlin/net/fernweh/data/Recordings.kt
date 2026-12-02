package net.fernweh.data

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import net.fernweh.core.gpx.GpxDocument
import net.fernweh.core.gpx.GpxPoint
import net.fernweh.core.gpx.GpxSegment
import net.fernweh.core.gpx.GpxTrack
import net.fernweh.core.gpx.GpxWriter
import net.fernweh.core.id.Uuid7
import net.fernweh.core.record.GpsFix
import kotlin.random.Random

/** The recording in progress (at most one): its clock and which segment points go to. */
@Entity(tableName = "recording")
class RecordingEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    val state: String,
    val segment: Int,
    /** Recording time of the closed segments. */
    @ColumnInfo(name = "active_ms") val activeMs: Long,
    /** When the open segment started; null while paused. */
    @ColumnInfo(name = "segment_started_at") val segmentStartedAt: Long?,
)

/** A recorded point, written the moment it is accepted (append-only). Room entities mirror their columns. */
@Entity(tableName = "recording_point", indices = [Index("recording_id")])
@Suppress("LongParameterList")
class RecordingPointEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    @ColumnInfo(name = "recording_id") val recordingId: String,
    val segment: Int,
    val lat: Double,
    val lon: Double,
    val ele: Double?,
    val time: Long,
    @ColumnInfo(name = "accuracy_m") val accuracyM: Double?,
)

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recording LIMIT 1")
    fun observeActive(): Flow<RecordingEntity?>

    @Query("SELECT * FROM recording LIMIT 1")
    suspend fun active(): RecordingEntity?

    @Insert
    suspend fun insert(recording: RecordingEntity)

    @Query(
        "UPDATE recording SET state = :state, segment = :segment, active_ms = :activeMs, " +
            "segment_started_at = :segmentStartedAt WHERE id = :id",
    )
    suspend fun update(id: String, state: String, segment: Int, activeMs: Long, segmentStartedAt: Long?)

    @Insert
    suspend fun insertPoint(point: RecordingPointEntity)

    @Query("SELECT * FROM recording_point WHERE recording_id = :id ORDER BY seq")
    fun observePoints(id: String): Flow<List<RecordingPointEntity>>

    @Query("SELECT * FROM recording_point WHERE recording_id = :id ORDER BY seq")
    suspend fun points(id: String): List<RecordingPointEntity>

    @Query("SELECT * FROM recording_point ORDER BY seq DESC LIMIT 1")
    suspend fun lastPoint(): RecordingPointEntity?

    @Query("SELECT COUNT(*) FROM recording_point WHERE recording_id = :id AND segment = :segment")
    suspend fun countIn(id: String, segment: Int): Int

    @Query("SELECT MAX(time) FROM recording_point WHERE recording_id = :id AND segment = :segment")
    suspend fun lastTimeIn(id: String, segment: Int): Long?

    @Query("DELETE FROM recording_point WHERE recording_id = :id")
    suspend fun deletePoints(id: String)

    @Query("DELETE FROM recording WHERE id = :id")
    suspend fun delete(id: String)
}

enum class RecordingState { RECORDING, PAUSED }

/** The recording in progress, as the screen and the service see it. */
data class ActiveRecording(
    val id: String,
    val startedAt: Long,
    val state: RecordingState,
    val segment: Int,
    val activeMs: Long,
    val segmentStartedAt: Long?,
)

data class RecordedPoint(val segment: Int, val lat: Double, val lon: Double, val ele: Double?, val time: Long)

/** The points as track parts, one per segment, in order. */
fun List<RecordedPoint>.parts(): List<List<GpxPoint>> =
    groupBy { it.segment }.entries.sortedBy { it.key }.map { (_, part) -> part.map { GpxPoint(it.lat, it.lon, it.ele, it.time) } }

/**
 * The recording in progress (docs/plans/m1-step5-design.md): the single source of truth for the
 * screen and the recording service. Points are written as they are accepted, so nothing is lost
 * when the app's process dies; [finish] turns them into a library trail.
 */
class Recordings(private val db: FernwehDatabase, private val library: Library, private val now: () -> Long) {
    private val dao = db.recordings()
    private val random = Random.Default

    val active: Flow<ActiveRecording?> = dao.observeActive().map { it?.toActive() }

    fun points(id: String): Flow<List<RecordedPoint>> = dao.observePoints(id).map { rows -> rows.map { it.toPoint() } }

    suspend fun lastPoint(): RecordedPoint? = dao.lastPoint()?.toPoint()

    /** Starts a recording, or returns the one already in progress (there is at most one). */
    suspend fun start(): String {
        dao.active()?.let { return it.id }
        val at = now()
        val id = Uuid7.next(at, random)
        dao.insert(RecordingEntity(id, at, RecordingState.RECORDING.name, segment = 0, activeMs = 0, segmentStartedAt = at))
        return id
    }

    /** Adds an accepted fix to the open segment, or to a new one after a GPS gap; ignored unless recording. */
    suspend fun append(fix: GpsFix, newSegment: Boolean) = write {
        val r = dao.active()?.takeIf { it.state == RecordingState.RECORDING.name } ?: return@write
        var segment = r.segment
        if (newSegment && dao.countIn(r.id, segment) > 0) {
            segment++
            dao.update(r.id, r.state, segment, r.activeMs, r.segmentStartedAt)
        }
        dao.insertPoint(
            RecordingPointEntity(
                recordingId = r.id,
                segment = segment,
                lat = fix.lat,
                lon = fix.lon,
                ele = fix.ele,
                time = fix.time,
                accuracyM = fix.accuracyM,
            ),
        )
    }

    suspend fun pause() = write {
        val r = dao.active()?.takeIf { it.state == RecordingState.RECORDING.name } ?: return@write
        val active = r.activeMs + (r.segmentStartedAt?.let { (now() - it).coerceAtLeast(0) } ?: 0)
        dao.update(r.id, RecordingState.PAUSED.name, r.segment, active, segmentStartedAt = null)
    }

    /**
     * Continues after a pause, or after an interruption (the app's process ended while recording),
     * in a new segment: no line across the gap. An interrupted segment ends with its last point,
     * so the time the app was gone doesn't count.
     */
    suspend fun resume() = write {
        val r = dao.active() ?: return@write
        val hasPoints = dao.countIn(r.id, r.segment) > 0
        val segment = if (hasPoints) r.segment + 1 else r.segment
        val openUntil = dao.lastTimeIn(r.id, r.segment) ?: r.segmentStartedAt
        val active = r.activeMs + (r.segmentStartedAt?.let { start -> ((openUntil ?: start) - start).coerceAtLeast(0) } ?: 0)
        dao.update(r.id, RecordingState.RECORDING.name, segment, active, segmentStartedAt = now())
    }

    suspend fun discard() = write {
        val r = dao.active() ?: return@write
        dao.deletePoints(r.id)
        dao.delete(r.id)
    }

    /** Each change reads and writes in one transaction: a pause can't be lost to a concurrent append. */
    private suspend fun write(block: suspend () -> Unit) {
        db.useWriterConnection { connection -> connection.immediateTransaction { block() } }
    }

    /**
     * Saves the recording as a library trail named [name] (one GPX segment per part) and ends it;
     * returns the trail's id. A recording without points leaves no trail and returns null.
     */
    suspend fun finish(name: String): String? {
        val r = dao.active() ?: return null
        val parts = dao.points(r.id).map { it.toPoint() }.parts()
        val id = if (parts.isEmpty()) {
            null
        } else {
            val doc = GpxDocument(creator = CREATOR, tracks = listOf(GpxTrack(name = name, segments = parts.map { GpxSegment(it) })))
            when (val result = library.import(GpxWriter.write(doc).encodeToByteArray(), fileName = null, origin = Origin.RECORDING)) {
                is ImportResult.Imported -> result.id
                is ImportResult.AlreadyThere -> result.id
                is ImportResult.Failed -> return null
            }
        }
        dao.deletePoints(r.id)
        dao.delete(r.id)
        return id
    }

    private fun RecordingEntity.toActive(): ActiveRecording {
        val known = RecordingState.entries.firstOrNull { it.name == state } ?: RecordingState.PAUSED
        return ActiveRecording(id, startedAt, known, segment, activeMs, segmentStartedAt)
    }

    private fun RecordingPointEntity.toPoint() = RecordedPoint(segment, lat, lon, ele, time)

    private companion object {
        const val CREATOR = "Fernweh"
    }
}
