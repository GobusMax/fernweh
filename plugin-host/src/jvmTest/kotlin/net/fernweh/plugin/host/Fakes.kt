@file:OptIn(ExperimentalTrailAnalysis::class)

package net.fernweh.plugin.host

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import net.fernweh.plugin.api.AnalysisEvent
import net.fernweh.plugin.api.Connector
import net.fernweh.plugin.api.ConnectorKind
import net.fernweh.plugin.api.Contribution
import net.fernweh.plugin.api.DataCategory
import net.fernweh.plugin.api.ExperimentalTrailAnalysis
import net.fernweh.plugin.api.FernwehPlugin
import net.fernweh.plugin.api.PluginDescriptor
import net.fernweh.plugin.api.PluginHost
import net.fernweh.plugin.api.Text
import net.fernweh.plugin.api.TrailAnalysisV1
import net.fernweh.plugin.api.TrailSnapshot
import net.fernweh.plugin.api.Trigger

internal val weather = Connector(
    "weather",
    ConnectorKind.PublicApi("https://api.example.org", listOf("/v1/forecast")),
    setOf(DataCategory.COARSE_LOCATION),
    Trigger.USER,
    Text("Cloud forecast", "Wolkenprognose"),
)

internal val publicData = Connector(
    "names",
    ConnectorKind.PublicApi("https://data.example.org", listOf("/names")),
    setOf(DataCategory.NONE),
    Trigger.APP,
    Text("Names", "Namen"),
)

internal fun descriptor(id: String = "test", min: Int = 1, max: Int = 1, connectors: List<Connector> = listOf(weather, publicData)) =
    PluginDescriptor(
        id, "1.0", 1, min, max, Text("Test", "Test"), Text("A test plugin", "Ein Test-Plugin"),
        listOf(Contribution.TrailAnalysis("analysis", Text("Analysis", "Analyse"))),
        connectors,
    )

/** A plugin whose analysis is [analysis]. */
internal class FakePlugin(
    override val descriptor: PluginDescriptor = descriptor(),
    private val analysis: (TrailSnapshot, PluginHost) -> Flow<AnalysisEvent> = { _, _ -> flowOf() },
) : FernwehPlugin {
    var created = 0

    override fun trailAnalysis(): TrailAnalysisV1 {
        created++
        return object : TrailAnalysisV1 {
            override fun analyse(trail: TrailSnapshot, plan: Map<String, String>, host: PluginHost) = analysis(trail, host)
        }
    }
}

internal class MemoryConsents : ConsentStore {
    val granted = MutableStateFlow(emptySet<Pair<String, String>>())

    override suspend fun isGranted(pluginId: String, connectorId: String) = (pluginId to connectorId) in granted.value

    override suspend fun set(pluginId: String, connectorId: String, granted: Boolean) {
        this.granted.value = if (granted) this.granted.value + (pluginId to connectorId) else this.granted.value - (pluginId to connectorId)
    }
}

internal class MemoryPluginData : PluginDataStore {
    val values = mutableMapOf<Triple<String, String?, String>, String>()

    override suspend fun get(pluginId: String, trailId: String?, key: String) = values[Triple(pluginId, trailId, key)]

    override suspend fun put(pluginId: String, trailId: String?, key: String, value: String?) {
        if (value == null) values.remove(Triple(pluginId, trailId, key)) else values[Triple(pluginId, trailId, key)] = value
    }
}

internal val trail = TrailSnapshot("t1", "Test", emptyList(), 1.0)

/** A host for runs that never call it. */
internal val noHost: PluginHost = object : PluginHost {
    override val language = "en"
    override val storage = PluginStorageFor("test", MemoryPluginData())

    override suspend fun terrain(
        needs: List<net.fernweh.plugin.api.TerrainNeed>,
        around: List<net.fernweh.plugin.api.SnapshotPoint>,
        onProgress: (Int, Int) -> Unit,
    ) = error("not used")

    override suspend fun get(connectorId: String, path: String, query: Map<String, String>) = error("not used")

    override fun log(message: String) = Unit
}
