package net.fernweh.data

import androidx.room3.AutoMigration
import androidx.room3.ConstructedBy
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.RawQuery
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.RoomRawQuery
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow

@Dao
interface TrailDao {
    @Insert
    suspend fun insert(trail: TrailEntity): Long

    @Insert
    suspend fun insert(geometry: GeometryEntity)

    @Insert
    suspend fun insertWaypoints(waypoints: List<WaypointEntity>)

    @Insert
    suspend fun insert(source: SourceFileEntity)

    @Query("SELECT * FROM trail WHERE uuid = :uuid AND deleted_at IS NULL")
    suspend fun trail(uuid: String): TrailEntity?

    @Query("SELECT * FROM trail WHERE source_hash = :hash AND deleted_at IS NULL LIMIT 1")
    suspend fun bySource(hash: String): TrailEntity?

    @Query("SELECT * FROM trail_geometry WHERE trail_id = :trailId")
    suspend fun geometry(trailId: Long): GeometryEntity?

    @Query("SELECT * FROM waypoint WHERE trail_id = :trailId AND deleted_at IS NULL ORDER BY position")
    suspend fun waypoints(trailId: Long): List<WaypointEntity>

    @Query("SELECT * FROM trail WHERE deleted_at IS NULL ORDER BY created_at")
    suspend fun all(): List<TrailEntity>

    @Query("UPDATE trail SET name = :name, edited = 1, updated_at = :stamp, rev = rev + 1 WHERE uuid = :uuid")
    suspend fun rename(uuid: String, name: String, stamp: Long)

    /** The pace is the app's, not the file's: it doesn't mark the trail as edited. */
    @Query("UPDATE trail SET pace = :pace, updated_at = :stamp, rev = rev + 1 WHERE uuid = :uuid")
    suspend fun setPace(uuid: String, pace: String?, stamp: Long)

    /** Keeps a tombstone (for sync) without the content. */
    @Query(
        "UPDATE trail SET deleted_at = :stamp, updated_at = :stamp, rev = rev + 1, name = '', description = '', " +
            "source_hash = NULL, source_name = NULL WHERE uuid = :uuid",
    )
    suspend fun tombstone(uuid: String, stamp: Long)

    @Query("DELETE FROM trail_geometry WHERE trail_id = :trailId")
    suspend fun deleteGeometry(trailId: Long)

    @Query("DELETE FROM waypoint WHERE trail_id = :trailId")
    suspend fun deleteWaypoints(trailId: Long)

    @Query("SELECT COUNT(*) FROM trail WHERE source_hash = :hash AND deleted_at IS NULL")
    suspend fun usesOfSource(hash: String): Int

    @Query("SELECT hash FROM source_file")
    suspend fun sourceHashes(): List<String>

    @Query("DELETE FROM source_file WHERE hash = :hash")
    suspend fun deleteSource(hash: String)

    @RawQuery(observedEntities = [TrailEntity::class])
    fun observe(query: RoomRawQuery): Flow<List<TrailEntity>>
}

@Database(
    entities = [
        TrailEntity::class, TrailFts::class, GeometryEntity::class, WaypointEntity::class, PluginDataEntity::class, SourceFileEntity::class,
        SettingEntity::class, RecordingEntity::class, RecordingPointEntity::class,
    ],
    version = 4,
    // 2: settings table (pace, map view). 3: trail.pace (a pace per trail). 4: recording, recording_point.
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
@ConstructedBy(FernwehDatabaseConstructor::class)
abstract class FernwehDatabase : RoomDatabase() {
    abstract fun trails(): TrailDao

    abstract fun settings(): SettingDao

    abstract fun recordings(): RecordingDao

    abstract fun pluginData(): PluginDataDao
}

@Suppress("KotlinNoActualForExpect")
expect object FernwehDatabaseConstructor : RoomDatabaseConstructor<FernwehDatabase> {
    override fun initialize(): FernwehDatabase
}

/** Bounding boxes of trails for map queries. Not a Room entity: Room has no R*Tree tables. */
internal const val CREATE_TRAIL_BBOX =
    "CREATE VIRTUAL TABLE IF NOT EXISTS trail_bbox USING rtree(id, min_lat, max_lat, min_lon, max_lon)"

private val createExtras = object : RoomDatabase.Callback() {
    override suspend fun onCreate(connection: SQLiteConnection) {
        connection.execSQL(CREATE_TRAIL_BBOX)
    }
}

/** Finishes a platform's database builder: bundled SQLite everywhere, the extra tables, I/O dispatcher. */
fun RoomDatabase.Builder<FernwehDatabase>.buildLibraryDatabase(): FernwehDatabase =
    setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addCallback(createExtras)
        .build()
