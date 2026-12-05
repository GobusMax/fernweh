package net.fernweh.ui.analysis

import androidx.compose.ui.text.intl.Locale
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import net.fernweh.data.PluginData
import net.fernweh.data.Settings
import net.fernweh.core.track.ProfilePoint
import net.fernweh.maps.TileKey
import net.fernweh.maps.TileSets
import net.fernweh.maps.TileStore
import net.fernweh.net.FetchResult
import net.fernweh.net.Gateway
import net.fernweh.net.Refusal
import net.fernweh.plugin.api.Contribution
import net.fernweh.plugin.api.PluginDescriptor
import net.fernweh.plugin.api.PluginHost
import net.fernweh.plugin.host.ConsentStore
import net.fernweh.plugin.host.Connectors
import net.fernweh.plugin.host.PluginDataStore
import net.fernweh.plugin.host.OffReason
import net.fernweh.plugin.host.PluginEntry
import net.fernweh.plugin.host.PluginHostFor
import net.fernweh.plugin.host.PluginPlans
import net.fernweh.plugin.host.PluginRegistry
import net.fernweh.plugin.host.PluginStatus
import net.fernweh.plugin.host.TerrainKey
import net.fernweh.plugin.host.TerrainPlanner
import net.fernweh.plugin.host.TerrainService
import net.fernweh.plugin.host.TerrainTiles
import net.fernweh.plugin.host.TileDownload
import net.fernweh.plugins.ridgelight.RidgeLightPlugin
import net.fernweh.ui.settings.PluginCard
import net.fernweh.ui.settings.pluginCard

/**
 * The plugins the app ships (docs/adr/0010-plugin-host.md): an explicit list. [ridgeLight] is
 * passed in because its first-party section and profile read the same instance.
 */
fun shippedPlugins(log: (String) -> Unit, ridgeLight: RidgeLightPlugin = RidgeLightPlugin()): PluginRegistry =
    PluginRegistry(listOf(ridgeLight), log = log)

/**
 * What the plugin host needs from the rest of the app, joined here: consent in settings, plugin
 * values in the library database, terrain from the tile store and the gateway.
 */
class PluginServices(
    val registry: PluginRegistry,
    gateway: Gateway,
    store: TileStore,
    private val settings: Settings,
    pluginData: PluginData,
    private val log: (String) -> Unit,
) {
    private val consents = object : ConsentStore {
        override suspend fun isGranted(pluginId: String, connectorId: String) = settings.consent(pluginId, connectorId)

        override suspend fun set(pluginId: String, connectorId: String, granted: Boolean) =
            settings.setConsent(pluginId, connectorId, granted)
    }

    val consent: ConsentStore get() = consents

    private val data = object : PluginDataStore {
        override suspend fun get(pluginId: String, trailId: String?, key: String) = pluginData.get(pluginId, trailId, key)

        override suspend fun put(pluginId: String, trailId: String?, key: String, value: String?) =
            pluginData.put(pluginId, trailId, key, value)
    }

    private val connectors = Connectors(gateway, consents)
    private val terrain = TerrainService(MapterhornTiles(store, gateway))

    val plans = PluginPlans(data)

    /** A host for one plugin's run, in the user's language now. */
    fun hostFor(descriptor: PluginDescriptor): PluginHost =
        PluginHostFor(descriptor, Locale.current.language, data, terrain, connectors, log)

    /** The (first) plugin that analyses trails, if one is shipped. */
    val trailAnalysis: PluginEntry? =
        registry.entries.firstOrNull { e -> e.descriptor.contributions.any { it is Contribution.TrailAnalysis } }

    private val turnedOffKnown = MutableStateFlow(false)

    fun trailAnalysisViewModel(entry: PluginEntry): TrailAnalysisViewModel =
        TrailAnalysisViewModel(entry, ::hostFor, plans, consents, turnedOffKnown.asStateFlow()) { Locale.current.language }

    /** Each shipped plugin's card for Settings, as its status and consents change. */
    val cards: Flow<List<PluginCard>> =
        if (registry.entries.isEmpty()) flowOf(emptyList()) else combine(registry.entries.map(::cardOf)) { it.toList() }

    /** Plugin [id]'s card; null if no such plugin is shipped. */
    fun card(id: String): Flow<PluginCard?> = registry.entry(id)?.let(::cardOf) ?: flowOf(null)

    private fun cardOf(entry: PluginEntry): Flow<PluginCard> {
        val id = entry.descriptor.id
        val grants = entry.descriptor.connectors.map { c -> settings.consentFlow(id, c.id).map { c.id to it } }
        val granted = if (grants.isEmpty()) flowOf(emptyMap()) else combine(grants) { it.toMap() }
        return combine(entry.status, granted) { status, g ->
            pluginCard(entry.descriptor, status, { g[it] == true }, TileSets.MAPTERHORN_HOST)
        }
    }

    /** The user's answer on a plugin's page: [granted] or withdrawn consent for its connector. */
    suspend fun setConsent(pluginId: String, connectorId: String, granted: Boolean) = settings.setConsent(pluginId, connectorId, granted)

    /** Turns plugin [id] on or off, and remembers it. Turning on also brings back one that failed too often. */
    suspend fun setOn(id: String, on: Boolean) {
        val entry = registry.entry(id) ?: return
        if (on) entry.turnOn() else entry.turnOff()
        settings.setPluginOn(id, on)
    }

    /** Turns off the plugins the user turned off before; analyses wait for this, so a plugin turned off never runs. */
    suspend fun loadTurnedOff() {
        for (entry in registry.entries) if (!settings.pluginOn(entry.descriptor.id)) entry.turnOff()
        turnedOffKnown.value = true
    }

    /**
     * The terrain tiles plugins ask for around a trail's profile [points] (what their runs get as
     * the trail), planned as the host plans their runs: kept with a trail made available offline.
     * Plugins the user turned off, or that can't run with this host, ask for none.
     */
    fun terrainTiles(points: List<ProfilePoint>): Set<TileKey> {
        val needs = registry.entries.filter { it.usable() }.flatMap { it.descriptor.terrainNeeds }.distinct()
        return TerrainPlanner.tiles(needs, points.map { it.toSnapshotPoint() })
            .mapTo(LinkedHashSet()) { TileKey(TileSets.mapterhorn.id, it.z, it.x, it.y) }
    }

    /** On, or off only for failing this session (it is back next time). */
    private fun PluginEntry.usable(): Boolean = when ((status.value as? PluginStatus.Off)?.reason) {
        null, is OffReason.Failing -> true
        OffReason.TurnedOff, is OffReason.IncompatibleApi -> false
    }
}

/** Terrain tiles for plugins: Mapterhorn's, from offline areas first, else through the gateway. */
internal class MapterhornTiles(private val store: TileStore, private val gateway: Gateway) : TerrainTiles {
    override suspend fun stored(key: TerrainKey): ByteArray? = store.tile(TileKey(TileSets.mapterhorn.id, key.z, key.x, key.y))

    override suspend fun download(key: TerrainKey): TileDownload {
        val url = TileSets.MAPTERHORN_TEMPLATE.replace("{z}", "${key.z}").replace("{x}", "${key.x}").replace("{y}", "${key.y}")
        return when (val result = gateway.get(url)) {
            is FetchResult.Ok -> TileDownload.Ok(result.bytes)
            FetchResult.NotFound -> TileDownload.NotThere
            is FetchResult.Refused -> if (result.reason == Refusal.OFFLINE) TileDownload.Offline else TileDownload.Failed
            is FetchResult.Failed -> if (result.status == null) TileDownload.Offline else TileDownload.Failed
            FetchResult.NotModified -> TileDownload.Failed
        }
    }
}
