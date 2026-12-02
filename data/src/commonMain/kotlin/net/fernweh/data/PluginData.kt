package net.fernweh.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query

@Dao
interface PluginDataDao {
    @Query("SELECT value FROM plugin_data WHERE plugin_id = :pluginId AND trail_uuid = :trailUuid AND data_key = :key")
    suspend fun get(pluginId: String, trailUuid: String, key: String): ByteArray?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: PluginDataEntity)

    @Query("DELETE FROM plugin_data WHERE plugin_id = :pluginId AND trail_uuid = :trailUuid AND data_key = :key")
    suspend fun delete(pluginId: String, trailUuid: String, key: String)
}

/**
 * Plugins' small values (docs/adr/0010-plugin-host.md), per plugin and per trail, or for the plugin
 * itself (trail null, stored as an empty trail id). A trail's values are deleted with the trail.
 * Kept on the phone; not synced.
 */
class PluginData(db: FernwehDatabase, private val now: () -> Long) {
    private val dao = db.pluginData()

    suspend fun get(pluginId: String, trailId: String?, key: String): String? = dao.get(pluginId, trailId.orEmpty(), key)?.decodeToString()

    suspend fun put(pluginId: String, trailId: String?, key: String, value: String?) {
        if (value == null) {
            dao.delete(pluginId, trailId.orEmpty(), key)
        } else {
            dao.put(PluginDataEntity(pluginId, trailId.orEmpty(), key, value.encodeToByteArray(), syncable = false, updatedAt = now()))
        }
    }
}
