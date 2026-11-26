package net.fernweh.spikes.room

import androidx.room3.ConstructedBy
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Fts5
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/** Integer row id for the R*Tree and FTS joins; the UUID is the stable identity. */
@Entity(tableName = "trail", indices = [Index(value = ["uuid"], unique = true)])
data class TrailEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val name: String,
    val description: String,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    @androidx.room3.ColumnInfo(defaultValue = "1") val rev: Long = 1,
)

@Fts5(contentEntity = TrailEntity::class)
@Entity(tableName = "trail_fts")
data class TrailFts(
    @PrimaryKey @androidx.room3.ColumnInfo(name = "rowid") val rowid: Long,
    val name: String,
    val description: String,
)

@Dao
interface TrailDao {
    @Insert
    suspend fun insert(trail: TrailEntity): Long

    @Query("SELECT trail.* FROM trail JOIN trail_fts ON trail.id = trail_fts.rowid WHERE trail_fts MATCH :query")
    suspend fun search(query: String): List<TrailEntity>
}

@Database(entities = [TrailEntity::class, TrailFts::class], version = 2)
@ConstructedBy(SpikeDbConstructor::class)
abstract class SpikeDb : RoomDatabase() {
    abstract fun trails(): TrailDao
}

@Suppress("KotlinNoActualForExpect")
expect object SpikeDbConstructor : RoomDatabaseConstructor<SpikeDb> {
    override fun initialize(): SpikeDb
}

/** Bounding boxes of trails, for "what is in this map area" queries. Not a Room entity. */
const val CREATE_BBOX =
    "CREATE VIRTUAL TABLE IF NOT EXISTS trail_bbox USING rtree(id, minLat, maxLat, minLon, maxLon)"

val MIGRATION_1_2 = object : Migration(1, 2) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE trail ADD COLUMN rev INTEGER NOT NULL DEFAULT 1")
        connection.execSQL(CREATE_BBOX)
    }
}

/** Creates what Room does not manage on a fresh install. */
val CREATE_EXTRAS = object : RoomDatabase.Callback() {
    override suspend fun onCreate(connection: SQLiteConnection) {
        connection.execSQL(CREATE_BBOX)
    }
}
