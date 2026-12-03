package net.fernweh.ui

import androidx.room3.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.fernweh.data.FernwehDatabase
import net.fernweh.maps.TileSets
import net.fernweh.plugin.api.Text
import net.fernweh.plugin.host.PluginStatus
import net.fernweh.plugins.ridgelight.RidgeLightPlugin
import net.fernweh.ui.about.MapTiles
import net.fernweh.ui.about.PluginConnection
import net.fernweh.ui.about.Terrain
import net.fernweh.ui.about.privacyRecipients
import net.fernweh.ui.settings.pluginCard
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class PrivacyTest {
    private val dir = Files.createTempDirectory("privacy").also { Files.createDirectories(it.resolve("tiles")) }

    @Test
    fun privacyNamesEveryHostTheAppMayContact() = runBlocking<Unit> {
        val graph = AppGraph(dir.toString(), "test", Room.databaseBuilder<FernwehDatabase>(dir.resolve("library.db").toString()))
        val named = privacyRecipients(graph.plugins.cards.first()).map { it.host }.toSet()
        assertEquals(graph.gateway.hosts, named, "the statement and the gateway's rules must list the same hosts")
    }

    @Test
    fun consentStateIsShown() {
        val allowed = pluginCard(RidgeLightPlugin.DESCRIPTOR, PluginStatus.Active, { true }, TileSets.MAPTERHORN_HOST)
        val forecast = privacyRecipients(listOf(allowed)).filterIsInstance<PluginConnection>().single()
        assertEquals("api.open-meteo.com", forecast.host)
        assertEquals("ridgelight", forecast.pluginId)
        assertEquals(true, forecast.connection.granted)
        assertEquals(true, forecast.connection.needsConsent)
    }

    @Test
    fun terrainNamesThePluginsThatUseIt() {
        val card = pluginCard(RidgeLightPlugin.DESCRIPTOR, PluginStatus.Active, { false }, TileSets.MAPTERHORN_HOST)
        val recipients = privacyRecipients(listOf(card))
        assertEquals(MapTiles(TileSets.OPENFREEMAP_HOST), recipients.first())
        assertEquals(Terrain(TileSets.MAPTERHORN_HOST, listOf(Text("Ridge Light", "Ridge Light"))), recipients[1])
        assertEquals(Terrain(TileSets.MAPTERHORN_HOST, emptyList()), privacyRecipients(emptyList())[1])
    }
}
