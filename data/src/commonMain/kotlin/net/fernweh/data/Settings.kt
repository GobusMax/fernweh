package net.fernweh.data

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.PrimaryKey
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import net.fernweh.core.pace.Pace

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

/**
 * Whether two fingers turn the map ([on]), and how far they must twist first ([startDegrees], 3° to
 * 30°): a larger angle keeps a pinch from turning it by accident. The angle is kept while off.
 */
data class MapTurning(val on: Boolean, val startDegrees: Double) {
    internal val stored: String get() = "${if (on) "on" else "off"}:$startDegrees"

    companion object {
        const val MIN = 3.0
        const val MAX = 30.0

        /** MapLibre's own behaviour. */
        val DEFAULT = MapTurning(on = true, startDegrees = MIN)
        private const val CLEAR_TWIST = 25.0

        /** The choice [stored] stands for: "on:12.0", or a name from before the slider; [DEFAULT] if unreadable. */
        internal fun of(stored: String?): MapTurning = when (stored) {
            "OFF" -> MapTurning(false, MIN)
            "CLEAR_TWIST" -> MapTurning(true, CLEAR_TWIST)
            "EASY" -> DEFAULT
            else -> {
                val on = stored?.substringBefore(':')
                val degrees = stored?.substringAfter(':', "")?.toDoubleOrNull()?.takeIf { it.isFinite() }
                if ((on == "on" || on == "off") && degrees != null) MapTurning(on == "on", degrees.coerceIn(MIN, MAX)) else DEFAULT
            }
        }
    }
}

/** Where the map looked when the app last showed it. */
data class SavedView(val lat: Double, val lon: Double, val zoom: Double)

/**
 * The app's settings, kept in the library database (schema 2). Unknown or unreadable values fall
 * back to the defaults, so a value written by a newer version never breaks an older one.
 */
@Suppress("TooManyFunctions") // a getter and a setter per setting
class Settings(db: FernwehDatabase) {
    private val dao = db.settings()

    /** The hiking pace for time estimates; Signposts unless the user chose another. */
    val pace: Flow<Pace> = dao.observe(PACE).map { Pace.of(it) ?: Pace.SIGNPOSTS }

    suspend fun setPace(pace: Pace) = dao.put(SettingEntity(PACE, pace.stored))

    /** Whether and how easily two fingers turn the map; [MapTurning.DEFAULT] unless the user chose another. */
    val mapTurning: Flow<MapTurning> = dao.observe(MAP_TURNING).map { MapTurning.of(it) }

    suspend fun setMapTurning(turning: MapTurning) {
        val degrees = turning.startDegrees.coerceIn(MapTurning.MIN, MapTurning.MAX)
        dao.put(SettingEntity(MAP_TURNING, turning.copy(startDegrees = degrees).stored))
    }

    /** Whether data lines use high-contrast colours and patterns (WCAG 1.4.1, 1.4.11); off until turned on. */
    val highContrastLines: Flow<Boolean> = dao.observe(HIGH_CONTRAST_LINES).map { it == ON }

    suspend fun setHighContrastLines(on: Boolean) = dao.put(SettingEntity(HIGH_CONTRAST_LINES, if (on) ON else OFF))

    suspend fun mapView(): SavedView? = dao.get(MAP_VIEW)?.split(',')?.mapNotNull { it.toDoubleOrNull() }
        ?.takeIf { it.size == VIEW_PARTS }?.let { (lat, lon, zoom) -> SavedView(lat, lon, zoom) }

    suspend fun setMapView(view: SavedView) = dao.put(SettingEntity(MAP_VIEW, "${view.lat},${view.lon},${view.zoom}"))

    /** Whether "Work offline" is on; off until the user turns it on. Read before anything is requested. */
    suspend fun workOffline(): Boolean = dao.get(WORK_OFFLINE) == ON

    suspend fun setWorkOffline(on: Boolean) = dao.put(SettingEntity(WORK_OFFLINE, if (on) ON else OFF))

    /** Whether the user agreed that [pluginId]'s connector [connectorId] may send its data (off until agreed). */
    suspend fun consent(pluginId: String, connectorId: String): Boolean = dao.get(consentKey(pluginId, connectorId)) == GRANTED

    suspend fun setConsent(pluginId: String, connectorId: String, granted: Boolean) =
        dao.put(SettingEntity(consentKey(pluginId, connectorId), if (granted) GRANTED else REFUSED))

    /** [consent], as it changes (for the plugin page's switch). */
    fun consentFlow(pluginId: String, connectorId: String): Flow<Boolean> =
        dao.observe(consentKey(pluginId, connectorId)).map { it == GRANTED }

    /** Whether plugin [pluginId] is on; on until the user turns it off. */
    suspend fun pluginOn(pluginId: String): Boolean = dao.get(pluginKey(pluginId)) != OFF

    suspend fun setPluginOn(pluginId: String, on: Boolean) = dao.put(SettingEntity(pluginKey(pluginId), if (on) ON else OFF))

    private fun pluginKey(pluginId: String) = "plugin.${escapeId(pluginId)}.on"

    /** `consent.<plugin>.<connector>`, with '.' and '%' in the ids escaped so two pairs never share a key. */
    private fun consentKey(pluginId: String, connectorId: String) = "consent.${escapeId(pluginId)}.${escapeId(connectorId)}"

    private fun escapeId(id: String) = id.replace("%", "%25").replace(".", "%2E")

    private companion object {
        const val GRANTED = "granted"
        const val REFUSED = "refused"
        const val ON = "on"
        const val OFF = "off"
        const val WORK_OFFLINE = "work.offline"
        const val PACE = "pace"
        const val MAP_VIEW = "map.view"
        const val MAP_TURNING = "map.turning"
        const val HIGH_CONTRAST_LINES = "lines.high-contrast"
        const val VIEW_PARTS = 3
    }
}
