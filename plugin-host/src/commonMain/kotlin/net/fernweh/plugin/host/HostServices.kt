package net.fernweh.plugin.host

import net.fernweh.plugin.api.ConnectorResult
import net.fernweh.plugin.api.PluginDescriptor
import net.fernweh.plugin.api.PluginHost
import net.fernweh.plugin.api.PluginStorage
import net.fernweh.plugin.api.SnapshotPoint
import net.fernweh.plugin.api.TerrainNeed
import net.fernweh.plugin.api.TerrainResult

/** Plugins' small values (the `plugin_data` table): per plugin, and per trail or for the plugin itself (null). */
interface PluginDataStore {
    suspend fun get(pluginId: String, trailId: String?, key: String): String?

    suspend fun put(pluginId: String, trailId: String?, key: String, value: String?)
}

/** A plugin's view of [data]: its own values only. */
class PluginStorageFor(private val pluginId: String, private val data: PluginDataStore) : PluginStorage {
    override suspend fun get(key: String, trailId: String?): String? = data.get(pluginId, trailId, key)

    override suspend fun put(key: String, value: String?, trailId: String?) = data.put(pluginId, trailId, key, value)
}

/**
 * What one plugin gets from the host: its own storage, terrain for the needs it declared (others
 * are ignored), requests through its own connectors, and a log line tagged with its id.
 */
class PluginHostFor(
    private val descriptor: PluginDescriptor,
    override val language: String,
    data: PluginDataStore,
    private val terrain: TerrainService,
    private val connectors: Connectors,
    private val logger: (String) -> Unit,
) : PluginHost {
    override val storage: PluginStorage = PluginStorageFor(descriptor.id, data)

    override suspend fun terrain(needs: List<TerrainNeed>, around: List<SnapshotPoint>, onProgress: (Int, Int) -> Unit): TerrainResult {
        val declared = needs.filter { it in descriptor.terrainNeeds }
        if (declared.size < needs.size) log("terrain needs not in the descriptor were ignored: ${needs - declared.toSet()}")
        return terrain.grids(declared, around, onProgress)
    }

    override suspend fun get(connectorId: String, path: String, query: Map<String, String>): ConnectorResult =
        connectors.get(descriptor, connectorId, path, query)

    override fun log(message: String) = logger("[${descriptor.id}] $message")
}
