package net.fernweh.ui

import net.fernweh.plugin.api.Connector
import net.fernweh.plugin.api.ConnectorKind
import net.fernweh.plugin.api.Contribution
import net.fernweh.plugin.api.DataCategory
import net.fernweh.plugin.api.PluginDescriptor
import net.fernweh.plugin.api.TerrainNeed
import net.fernweh.plugin.api.Text
import net.fernweh.plugin.api.Trigger
import net.fernweh.plugin.host.OffReason
import net.fernweh.plugin.host.PluginStatus
import net.fernweh.plugins.ridgelight.RidgeLightPlugin
import net.fernweh.ui.settings.Connection
import net.fernweh.ui.settings.pluginCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PluginCardTest {
    private val ridgeLight = RidgeLightPlugin.DESCRIPTOR

    @Test
    fun aCardSaysWhatGoesWhere() {
        val card = pluginCard(ridgeLight, PluginStatus.Active, granted = { false }, terrainHost = "tiles.mapterhorn.com")
        assertEquals(listOf(Text("Sun and shade", "Sonne und Schatten")), card.contributions)
        val forecast = card.connections.single()
        assertEquals(
            Connection(
                connectorId = "open-meteo",
                purpose = Text("Cloud forecast along the trail", "Wolkenprognose entlang der Tour"),
                host = "api.open-meteo.com",
                sends = setOf(DataCategory.COARSE_LOCATION),
                trigger = Trigger.USER,
                needsConsent = true,
                granted = false,
            ),
            forecast,
        )
        assertEquals("1.0", card.version)
        assertNull(card.off)
    }

    @Test
    fun terrainIsListedWhenNeeded() {
        assertEquals("tiles.mapterhorn.com", pluginCard(ridgeLight, PluginStatus.Active, { false }, "tiles.mapterhorn.com").terrainHost)
        val noTerrain = ridgeLight.copy(terrainNeeds = emptyList<TerrainNeed>())
        assertNull(pluginCard(noTerrain, PluginStatus.Active, { false }, "tiles.mapterhorn.com").terrainHost)
    }

    @Test
    fun theRowNamesWhereItMaySend() {
        assertEquals(emptyList(), pluginCard(ridgeLight, PluginStatus.Active, { false }, "t").maySendTo)
        assertEquals(listOf("open-meteo.com"), pluginCard(ridgeLight, PluginStatus.Active, { it == "open-meteo" }, "t").maySendTo)
    }

    @Test
    fun aConnectorThatSendsNothingHasNoSwitch() {
        val names = Connector(
            "names", ConnectorKind.PublicApi("https://www.example.org", listOf("/names")), setOf(DataCategory.NONE), Trigger.APP,
            Text("Place names", "Ortsnamen"),
        )
        val plugin = PluginDescriptor(
            "p", "2", 1, 1, 1, Text("P", "P"), Text("", ""), listOf(Contribution.TrailAnalysis("a", Text("A", "A"))),
            connectors = listOf(names),
        )
        val connection = pluginCard(plugin, PluginStatus.Active, { false }, "t").connections.single()
        assertEquals(false, connection.needsConsent)
        assertEquals(emptySet(), connection.sends)
        assertEquals("example.org", connection.provider)
        assertEquals(emptyList(), pluginCard(plugin, PluginStatus.Active, { true }, "t").maySendTo, "only what needs consent is named")
    }

    @Test
    fun aTurnedOffPluginSaysWhy() {
        val off = pluginCard(ridgeLight, PluginStatus.Off(OffReason.Failing("boom")), { false }, "t")
        assertEquals(OffReason.Failing("boom"), off.off)
    }
}
