@file:OptIn(ExperimentalTrailAnalysis::class)

package net.fernweh.plugins.ridgelight

import net.fernweh.plugin.api.Connector
import net.fernweh.plugin.api.ConnectorKind
import net.fernweh.plugin.api.Contribution
import net.fernweh.plugin.api.DataCategory
import net.fernweh.plugin.api.ExperimentalTrailAnalysis
import net.fernweh.plugin.api.FernwehPlugin
import net.fernweh.plugin.api.PLUGIN_API_LEVEL
import net.fernweh.plugin.api.PluginDescriptor
import net.fernweh.plugin.api.TerrainNeed
import net.fernweh.plugin.api.Text
import net.fernweh.plugin.api.Trigger
import net.ridgelight.core.dem.TilePlanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Clock

/**
 * Ridge Light as a Fernweh plugin: for a trail and a start time, where you walk in sun, in the
 * shade of the terrain, or after sunset (an estimate from terrain and the trail's pace).
 */
class RidgeLightPlugin(private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() }) : FernwehPlugin {
    override val descriptor: PluginDescriptor = DESCRIPTOR

    private val _state = MutableStateFlow<RidgeLightState?>(null)

    /** What Ridge Light's own section and profile draw: the last analysed trail's, from every analysis this plugin made. */
    internal val state: StateFlow<RidgeLightState?> = _state.asStateFlow()

    /** A new analysis each time: the host keeps one, and asks again to start afresh (nothing of the old one shows). */
    override fun trailAnalysis(): RidgeLightAnalysis = RidgeLightAnalysis(now, _state).also { _state.value = null }

    companion object {
        const val ID = "ridgelight"
        const val OPEN_METEO = "open-meteo"

        val DESCRIPTOR = PluginDescriptor(
            id = ID,
            version = "1.0",
            apiLevel = PLUGIN_API_LEVEL,
            minHostApi = 1,
            maxHostApi = 1,
            name = Text("Ridge Light", "Ridge Light"),
            description = Text(
                "Where you walk in sun or in the shade of the mountains, for the start time you choose.",
                "Wo du in der Sonne oder im Schatten der Berge gehst, für die Startzeit deiner Wahl.",
            ),
            contributions = listOf(
                Contribution.TrailAnalysis(
                    "sun",
                    title = Text("Sun and shade", "Sonne und Schatten"),
                    start = Text("Show sun and shade", "Sonne und Schatten zeigen"),
                ),
            ),
            connectors = listOf(
                Connector(
                    OPEN_METEO,
                    ConnectorKind.PublicApi("https://api.open-meteo.com", listOf("/v1/forecast")),
                    setOf(DataCategory.COARSE_LOCATION),
                    Trigger.USER,
                    Text("Cloud forecast along the trail", "Wolkenprognose entlang der Tour"),
                ),
            ),
            // Mapterhorn's 512 px tiles: z12 near the trail, z10 out to the horizon.
            terrainNeeds = TilePlanner.MAPTERHORN_LEVELS.map { TerrainNeed(it.zoom, it.radiusM, it.tileSize) },
        )
    }
}
