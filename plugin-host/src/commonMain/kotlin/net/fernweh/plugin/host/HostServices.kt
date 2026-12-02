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

/**
 * A plugin's view of [data]: its own values only. Keys starting with [HOST_PREFIX] are the host's
 * (such as [PluginPlans]), so a plugin can neither read nor overwrite them.
 */
class PluginStorageFor(private val pluginId: String, private val data: PluginDataStore) : PluginStorage {
    override suspend fun get(key: String, trailId: String?): String? = data.get(pluginId, trailId, checked(key))

    override suspend fun put(key: String, value: String?, trailId: String?) = data.put(pluginId, trailId, checked(key), value)

    private fun checked(key: String): String {
        require(!key.startsWith(HOST_PREFIX)) { "Keys starting with $HOST_PREFIX are the host's" }
        return key
    }

    companion object {
        const val HOST_PREFIX = "host."
    }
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

/**
 * Each plugin's plan per trail (what the user chose for its analysis there), kept by the host in
 * the plugin's data under [KEY]. No plan means the trail was never analysed; an empty one means
 * analysed with the plugin's defaults.
 */
class PluginPlans(private val data: PluginDataStore) {
    suspend fun get(pluginId: String, trailId: String): Map<String, String>? = data.get(pluginId, trailId, KEY)?.let(::decode)

    suspend fun set(pluginId: String, trailId: String, plan: Map<String, String>) = data.put(pluginId, trailId, KEY, encode(plan))

    private companion object {
        const val KEY = PluginStorageFor.HOST_PREFIX + "plan"

        /** One "key=value" line per entry; '%', '=' and line breaks escaped. */
        fun encode(plan: Map<String, String>): String = plan.entries.joinToString("\n") { (k, v) -> escape(k) + "=" + escape(v) }

        /** The entries of [text]; a line without '=' (never written by [encode]) is skipped. */
        fun decode(text: String): Map<String, String> = text.split('\n').mapNotNull { line ->
            val i = line.indexOf('=')
            if (i < 0) null else unescape(line.substring(0, i)) to unescape(line.substring(i + 1))
        }.toMap()

        fun escape(s: String) = s.replace("%", "%25").replace("=", "%3D").replace("\n", "%0A")

        fun unescape(s: String) = s.replace("%0A", "\n").replace("%3D", "=").replace("%25", "%")
    }
}
