package net.fernweh.data

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.PrimaryKey
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import net.fernweh.core.pace.PacePreset

/** One setting: a key and its value as text. Device-local, never synced or exported. */
@Entity(tableName = "setting")
class SettingEntity(@PrimaryKey val key: String, val value: String)

@Dao
interface SettingDao {
    @Query("SELECT value FROM setting WHERE `key` = :key")
    suspend fun get(key: String): String?

    @Query("SELECT value FROM setting WHERE `key` = :key")
    fun observe(key: String): Flow<String?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(setting: SettingEntity)
}

/** How two-finger turning rotates the map: not at all, only after a clear twist, or easily. */
enum class MapTurning { OFF, CLEAR_TWIST, EASY }

/** Where the map looked when the app last showed it. */
data class SavedView(val lat: Double, val lon: Double, val zoom: Double)

/**
 * The app's settings, kept in the library database (schema 2). Unknown or unreadable values fall
 * back to the defaults, so a value written by a newer version never breaks an older one.
 */
class Settings(db: FernwehDatabase) {
    private val dao = db.settings()

    /** The hiking pace for time estimates; Signposts unless the user chose another. */
    val pace: Flow<PacePreset> = dao.observe(PACE).map { v -> PacePreset.entries.firstOrNull { it.name == v } ?: PacePreset.SIGNPOSTS }

    suspend fun setPace(pace: PacePreset) = dao.put(SettingEntity(PACE, pace.name))

    /** Whether two fingers turn the map; Easy (MapLibre's own behaviour) unless the user chose another. */
    val mapTurning: Flow<MapTurning> =
        dao.observe(MAP_TURNING).map { v -> MapTurning.entries.firstOrNull { it.name == v } ?: MapTurning.EASY }

    suspend fun setMapTurning(turning: MapTurning) = dao.put(SettingEntity(MAP_TURNING, turning.name))

    suspend fun mapView(): SavedView? = dao.get(MAP_VIEW)?.split(',')?.mapNotNull { it.toDoubleOrNull() }
        ?.takeIf { it.size == VIEW_PARTS }?.let { (lat, lon, zoom) -> SavedView(lat, lon, zoom) }

    suspend fun setMapView(view: SavedView) = dao.put(SettingEntity(MAP_VIEW, "${view.lat},${view.lon},${view.zoom}"))

    /** Whether the user agreed that [pluginId]'s connector [connectorId] may send its data (off until agreed). */
    suspend fun consent(pluginId: String, connectorId: String): Boolean = dao.get(consentKey(pluginId, connectorId)) == GRANTED

    suspend fun setConsent(pluginId: String, connectorId: String, granted: Boolean) =
        dao.put(SettingEntity(consentKey(pluginId, connectorId), if (granted) GRANTED else REFUSED))

    /** `consent.<plugin>.<connector>`, with '.' and '%' in the ids escaped so two pairs never share a key. */
    private fun consentKey(pluginId: String, connectorId: String) = "consent.${escapeId(pluginId)}.${escapeId(connectorId)}"

    private fun escapeId(id: String) = id.replace("%", "%25").replace(".", "%2E")

    private companion object {
        const val GRANTED = "granted"
        const val REFUSED = "refused"
        const val PACE = "pace"
        const val MAP_VIEW = "map.view"
        const val MAP_TURNING = "map.turning"
        const val VIEW_PARTS = 3
    }
}
