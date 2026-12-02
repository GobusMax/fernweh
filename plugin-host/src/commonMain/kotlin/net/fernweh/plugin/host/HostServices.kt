package net.fernweh.plugin.host

import net.fernweh.plugin.api.PluginStorage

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
