package net.fernweh.data

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Fts5
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * A trail: a recorded or imported track, or a planned route (docs/adr/0003-data-model.md).
 * [uuid] is the identity across devices; [id] is the local row id the search index and the
 * spatial index join on. [updatedAt] is a hybrid-logical-clock stamp, [deletedAt] a tombstone.
 */
@Entity(tableName = "trail", indices = [Index(value = ["uuid"], unique = true), Index(value = ["source_hash"])])
data class TrailEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val kind: String,
    val origin: String,
    val name: String,
    val description: String,
    @ColumnInfo(name = "source_hash") val sourceHash: String?,
    @ColumnInfo(name = "source_name") val sourceName: String?,
    /** True once the trail differs from its source file, so exports are written fresh. */
    val edited: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    val rev: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
    @ColumnInfo(name = "distance_m") val distanceM: Double,
    @ColumnInfo(name = "ascent_m") val ascentM: Double?,
    @ColumnInfo(name = "descent_m") val descentM: Double?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long?,
    @ColumnInfo(name = "started_at") val startedAt: Long?,
    @ColumnInfo(name = "point_count") val pointCount: Int,
    /** The walking pace chosen for this trail ([net.fernweh.core.pace.PacePreset] name); null: the default. */
    val pace: String? = null,
)

/** Full-text search over names and descriptions; accents are ignored ("hohenweg" finds "Höhenweg"). */
@Fts5(contentEntity = TrailEntity::class)
@Entity(tableName = "trail_fts")
data class TrailFts(
    @PrimaryKey @ColumnInfo(name = "rowid") val rowid: Long,
    val name: String,
    val description: String,
)

/**
 * A trail's points, immutable: [parts] in [codec] encoding (track segments, then route points),
 * kept XML of individual points in [pointRests], and the rest of the GPX document in [document].
 */
@Entity(
    tableName = "trail_geometry",
    foreignKeys = [ForeignKey(TrailEntity::class, ["id"], ["trail_id"], onDelete = ForeignKey.CASCADE)],
)
class GeometryEntity(
    @PrimaryKey @ColumnInfo(name = "trail_id") val trailId: Long,
    val codec: Int,
    val parts: ByteArray,
    @ColumnInfo(name = "point_rests") val pointRests: String?,
    val document: String,
)

@Entity(
    tableName = "waypoint",
    foreignKeys = [ForeignKey(TrailEntity::class, ["id"], ["trail_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["uuid"], unique = true), Index(value = ["trail_id"])],
)
data class WaypointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    @ColumnInfo(name = "trail_id") val trailId: Long?,
    val position: Int,
    val lat: Double,
    val lon: Double,
    val ele: Double?,
    val time: Long?,
    val name: String?,
    val description: String?,
    val symbol: String?,
    val type: String?,
    /** Kept XML of the way point and its namespaces, as JSON ([RawJson]). */
    val rest: String?,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    val rev: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
)

/** Data plugins keep, per plugin and optionally per trail ("" for none). [syncable] data may later leave the device. */
@Entity(tableName = "plugin_data", primaryKeys = ["plugin_id", "trail_uuid", "data_key"])
class PluginDataEntity(
    @ColumnInfo(name = "plugin_id") val pluginId: String,
    @ColumnInfo(name = "trail_uuid") val trailUuid: String,
    @ColumnInfo(name = "data_key") val key: String,
    val value: ByteArray,
    val syncable: Boolean,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** An imported original file, stored unchanged under its SHA-256 in the blob store. */
@Entity(tableName = "source_file")
data class SourceFileEntity(
    @PrimaryKey val hash: String,
    val name: String?,
    val size: Long,
    @ColumnInfo(name = "imported_at") val importedAt: Long,
)
