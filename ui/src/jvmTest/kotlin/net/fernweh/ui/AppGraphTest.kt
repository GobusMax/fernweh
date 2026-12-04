package net.fernweh.ui

import androidx.room3.Room
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import net.fernweh.data.FernwehDatabase
import net.fernweh.data.SavedView
import net.fernweh.data.Settings
import net.fernweh.data.buildLibraryDatabase
import net.fernweh.maps.MapView
import net.fernweh.core.track.ProfilePoint
import net.fernweh.plugin.host.OffReason
import net.fernweh.plugin.host.PluginStatus
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class AppGraphTest {
    // The app creates the tiles folder at start (FernwehApplication); without it the tile store can't open.
    private val dir = Files.createTempDirectory("graph").also { Files.createDirectories(it.resolve("tiles")) }
    private val dbPath = dir.resolve("library.db").toString()

    private fun graph() = AppGraph(dir.toString(), "test", Room.databaseBuilder<FernwehDatabase>(dbPath))

    private suspend fun stored(): SavedView? {
        val db = Room.databaseBuilder<FernwehDatabase>(dbPath).buildLibraryDatabase()
        return Settings(db).mapView().also { db.close() }
    }

    @Test
    fun theSavedMapViewIsReadyBeforeTheMapIsShown() = runBlocking<Unit> {
        Room.databaseBuilder<FernwehDatabase>(dbPath).buildLibraryDatabase().also {
            Settings(it).setMapView(SavedView(47.0, 8.5, 11.0))
            it.close()
        }
        val graph = graph()
        graph.loadMapView()
        withTimeout(5_000) { graph.mapViewReady.first { it } }
        assertEquals(MapView(47.0, 8.5, 11.0), graph.mapView.value)
    }

    @Test
    fun mapViewSavesAreConflatedToTheLast() = runBlocking<Unit> {
        val graph = graph()
        graph.loadMapView()
        repeat(5) { graph.saveMapView(MapView(46.0 + it, 7.0, 12.0)) }
        delay(3_500)
        assertEquals(SavedView(50.0, 7.0, 12.0), stored())
    }

    @Test
    fun aPluginTurnedOffStaysOffFromTheStartAndAddsNoTerrain() = runBlocking<Unit> {
        Room.databaseBuilder<FernwehDatabase>(dbPath).buildLibraryDatabase().also {
            Settings(it).setPluginOn("ridgelight", false)
            it.close()
        }
        val graph = graph()
        val points = listOf(ProfilePoint(0.0, 47.05, 8.48, 1700.0, 0), ProfilePoint(900.0, 47.056, 8.485, 1797.0, 0))
        graph.loadMapView()
        assertEquals(PluginStatus.Off(OffReason.TurnedOff), graph.plugins.registry.entry("ridgelight")!!.status.value)
        assertEquals(emptySet(), graph.pluginTerrainTiles(points), "no terrain kept for a plugin that is off")

        graph.plugins.setOn("ridgelight", true)
        assertEquals(PluginStatus.Active, graph.plugins.registry.entry("ridgelight")!!.status.value)
        assert(graph.pluginTerrainTiles(points).isNotEmpty())
        val db = Room.databaseBuilder<FernwehDatabase>(dbPath).buildLibraryDatabase()
        assertEquals(true, Settings(db).pluginOn("ridgelight"), "remembered")
        db.close()
    }

    @Test
    fun workOfflineHoldsFromTheFirstRequest() = runBlocking<Unit> {
        Room.databaseBuilder<FernwehDatabase>(dbPath).buildLibraryDatabase().also {
            Settings(it).setWorkOffline(true)
            it.close()
        }
        val graph = graph()
        graph.loadMapView()
        withTimeout(5_000) { graph.mapViewReady.first { it } }
        assertEquals(true, graph.gateway.offline.value, "maps show only after the map view is read, and by then nothing may go out")
    }

    @Test
    fun workOfflineChangesAreStored() = runBlocking<Unit> {
        val graph = graph()
        graph.loadMapView()
        graph.gateway.offline.value = true
        withTimeout(5_000) { while (!storedWorkOffline()) delay(50) }
        graph.gateway.offline.value = false
        withTimeout(5_000) { while (storedWorkOffline()) delay(50) }
    }

    private suspend fun storedWorkOffline(): Boolean {
        val db = Room.databaseBuilder<FernwehDatabase>(dbPath).buildLibraryDatabase()
        return Settings(db).workOffline().also { db.close() }
    }

    @Test
    fun workOfflineTurnedOnBeforeTheSettingIsReadStaysOn() = runBlocking<Unit> {
        val graph = graph()
        graph.gateway.offline.value = true // the switch is usable at once; the stored value (off) arrives later
        graph.loadMapView()
        assertEquals(true, graph.gateway.offline.value, "the user's choice wins over the older stored value")
        withTimeout(5_000) { while (!storedWorkOffline()) delay(50) }
    }
}
