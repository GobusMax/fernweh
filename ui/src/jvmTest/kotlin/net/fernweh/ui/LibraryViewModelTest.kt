package net.fernweh.ui

import androidx.room3.Room
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.yield
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import net.fernweh.core.id.HybridClock
import net.fernweh.data.FernwehDatabase
import net.fernweh.data.ImportProblem
import net.fernweh.data.Library
import net.fernweh.data.buildLibraryDatabase
import net.fernweh.data.details
import net.fernweh.data.platformBlobFiles
import net.fernweh.ui.library.LibraryAction
import net.fernweh.ui.library.LibraryMessage
import net.fernweh.ui.library.LibraryViewModel
import net.fernweh.maps.AreaDownloader
import net.fernweh.maps.AreaKind
import net.fernweh.maps.AreaLayer
import net.fernweh.maps.AreaStatus
import net.fernweh.maps.CorridorLayer
import net.fernweh.maps.OfflineAreas
import net.fernweh.maps.OfflineSource
import net.fernweh.maps.TileKey
import net.fernweh.maps.TileSets
import net.fernweh.maps.TileStore
import net.fernweh.net.Gateway
import net.fernweh.net.HostRule
import net.fernweh.plugin.api.SnapshotPoint
import net.fernweh.plugin.host.TerrainPlanner
import net.fernweh.plugins.ridgelight.RidgeLightPlugin
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import androidx.lifecycle.viewModelScope
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun gpx(name: String, points: Int, step: Double, lon: Double = 7.0) = buildString {
    append("""<gpx version="1.1"><trk><name>$name</name><trkseg>""")
    repeat(points) { append("""<trkpt lat="${46.0 + it * step}" lon="$lon"><ele>${500 + it}</ele></trkpt>""") }
    append("</trkseg></trk></gpx>")
}.encodeToByteArray()

/** Waits in real time: the database answers on its own I/O threads, outside the test's virtual clock. */
private suspend fun <T> real(block: suspend () -> T): T =
    withContext(Dispatchers.Default.limitedParallelism(1)) { withTimeout(10_000) { block() } }

private class FakeFiles(var toPick: List<PickedFile> = emptyList()) : PlatformFiles {
    val shared = mutableListOf<String>()
    val saved = mutableListOf<String>()
    override suspend fun pickGpx() = toPick
    override suspend fun share(fileName: String, mimeType: String, bytes: ByteArray) {
        shared += fileName
    }
    override suspend fun save(fileName: String, mimeType: String, bytes: ByteArray): Boolean {
        saved += fileName
        return true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    private val db = Room.inMemoryDatabaseBuilder<FernwehDatabase>().buildLibraryDatabase()
    private val library = Library(db, platformBlobFiles(Files.createTempDirectory("blobs").toString()), HybridClock { 1L }, { 1L })
    private val inbox = ImportInbox(library)
    private val files = FakeFiles()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val gateway = Gateway(
        "Fernweh-Android/test",
        listOf(HostRule(TileSets.MAPTERHORN_HOST, "terrain")),
        MockEngine { respond(ByteArray(10), HttpStatusCode.OK) },
    )
    private val store = TileStore(Files.createTempDirectory("tiles").resolve("tiles.db").toString(), now = { 1L })

    /** Terrain only, so the test needs neither the bundled style nor OpenFreeMap. */
    private val terrainOnly = object : OfflineSource {
        override val layers = listOf(AreaLayer(TileSets.mapterhorn, 8..12))
        override fun corridorLayers(radiusMeters: Double) = layers.map { CorridorLayer(it.set, it.zooms, radiusMeters) }
        override suspend fun templates() = mapOf(TileSets.mapterhorn.id to TileSets.MAPTERHORN_TEMPLATE)
        override fun offlineResources() = emptyList<String>()
    }
    private val offline = OfflineAreas(store, terrainOnly, AreaDownloader(gateway, store), scope)

    private fun viewModel() =
        LibraryViewModel(library, inbox, files, TrailActions(library, offline, files, gateway) { emptySet() }, offline).tracked()

    /** View models made by a test; their scopes end with it, before Main is reset. */
    private val created = mutableListOf<androidx.lifecycle.ViewModel>()

    private fun <T : androidx.lifecycle.ViewModel> T.tracked(): T = also { created += it }

    @BeforeTest
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun close() {
        created.forEach { it.viewModelScope.cancel() }
        scope.cancel()
        Dispatchers.resetMain()
        db.close()
    }

    private suspend fun LibraryViewModel.awaitTrails(count: Int) = real { state.first { it.trails?.size == count } }

    @Test
    fun importsPickedFilesAndReportsOnce() = runTest {
        files.toPick = listOf(PickedFile("long.gpx", gpx("Long walk", 200, 0.0001)), PickedFile("notes.gpx", "hello".encodeToByteArray()))
        val vm = viewModel()
        val message = async { real { vm.messages.first() } }
        vm.onAction(LibraryAction.Import)
        assertEquals(listOf("Long walk"), vm.awaitTrails(1).trails!!.map { it.name })
        val summary = (message.await() as LibraryMessage.Imported).summary
        assertEquals(1, summary.imported)
        assertEquals(listOf("notes.gpx" to ImportProblem.NOT_GPX), summary.failed)
        // Marked shown right after it is handed to the screen; the screen may get it first.
        assertEquals(null, real { inbox.pending.first { it == null } }, "shown once, then cleared")
    }

    @Test
    fun searchesSharesAndExports() = runTest {
        library.import(gpx("Long walk", 200, 0.0001), "a.gpx")
        library.import(gpx("Tiny loop", 3, 0.00001), "b.gpx")
        val vm = viewModel()
        val trails = vm.awaitTrails(2).trails!!
        vm.onAction(LibraryAction.Search("tiny"))
        assertEquals(listOf("Tiny loop"), real { vm.state.first { it.query == "tiny" && it.trails?.size == 1 } }.trails!!.map { it.name })

        val nothingLeft = async { real { vm.messages.first() } }
        vm.onAction(LibraryAction.Share(trails.single { it.name == "Tiny loop" }.id, safely = true))
        assertEquals(LibraryMessage.Trail(TrailMessage.NothingLeftToShare), nothingLeft.await())

        vm.onAction(LibraryAction.Share(trails.single { it.name == "Long walk" }.id, safely = true))
        real { while (files.shared.isEmpty()) yield() }
        assertEquals(listOf("Long walk.gpx"), files.shared)

        val exported = async { real { vm.messages.first() } }
        vm.onAction(LibraryAction.ExportAll)
        assertEquals(LibraryMessage.ExportedAll, exported.await())
        assertTrue(files.saved.single().endsWith(".zip"))

        vm.onAction(LibraryAction.Search(""))
        vm.onAction(LibraryAction.DeleteAll)
        vm.awaitTrails(0)
    }

    @Test
    fun makesATrailAvailableOfflineAfterAskingAndRemovesItsMapWithTheTrail() = runTest {
        library.import(gpx("Long walk", 200, 0.0001), "a.gpx")
        val vm = viewModel()
        val id = vm.awaitTrails(1).trails!!.single().id

        gateway.offline.value = true
        val refused = async { real { vm.messages.first() } }
        vm.onAction(LibraryAction.MakeOffline(id, "Long walk"))
        assertEquals(LibraryMessage.Trail(TrailMessage.WorkOfflineOn), refused.await())
        gateway.offline.value = false

        vm.onAction(LibraryAction.MakeOffline(id, "Long walk"))
        val offer = real { vm.state.first { it.offlineOffer != null } }.offlineOffer!!
        assertEquals(id, offer.trailId)
        assertTrue(offer.approxBytes > 0)
        assertTrue(store.areas().isEmpty(), "nothing is downloaded before the user agrees")

        val started = async { real { vm.messages.first() } }
        vm.onAction(LibraryAction.ConfirmOffline)
        assertEquals(LibraryMessage.Trail(TrailMessage.OfflineStarted("Long walk")), started.await())
        real { vm.state.first { it.offline[id] == AreaStatus.Complete && it.offlineOffer == null } }
        assertEquals(AreaKind.TRAIL, store.areas().single().first.kind)

        vm.onAction(LibraryAction.Delete(id))
        real { vm.state.first { it.trails?.isEmpty() == true && it.offline.isEmpty() } }
        assertTrue(store.areas().isEmpty())
        assertEquals(0, store.summary().values.sumOf { it.first }, "its tiles are gone too")
    }

    @Test
    fun deletingSaysWhatWasDeleted() = runTest {
        library.import(gpx("Old loop", 50, 0.0001), "a.gpx")
        val vm = viewModel()
        val id = vm.awaitTrails(1).trails!!.single().id
        vm.onAction(LibraryAction.Delete(id))
        assertEquals(LibraryMessage.Trail(TrailMessage.Deleted("Old loop")), real { vm.messages.first() })
    }

    @Test
    fun exportingAllIsRememberedForDeleteAll() = runTest {
        library.import(gpx("Old loop", 50, 0.0001), "a.gpx")
        val vm = viewModel()
        vm.awaitTrails(1)
        assertEquals(false, vm.state.value.exportedAll)
        vm.onAction(LibraryAction.ExportAll)
        assertTrue(real { vm.state.first { it.exportedAll } }.exportedAll, "the delete-all dialog can say the copy is made")
    }

    @Test
    fun aTrailsOfflineMapSizeIsKnownBeforeDeleting() = runTest {
        library.import(gpx("Long walk", 200, 0.0001), "a.gpx")
        val vm = viewModel()
        val trail = vm.awaitTrails(1).trails!!.single()
        vm.onAction(LibraryAction.MakeOffline(trail.id, trail.name))
        real { vm.state.first { it.offlineOffer != null } }
        vm.onAction(LibraryAction.ConfirmOffline)
        val bytes = real { vm.state.first { (it.offlineBytes[trail.id] ?: 0L) > 0L && it.offline[trail.id] == AreaStatus.Complete } }
        assertTrue(bytes.offlineBytes.getValue(trail.id) > 0L)
    }

    @Test
    fun aCopyStopsCountingOnceTrailsChange() = runTest {
        library.import(gpx("Old loop", 50, 0.0001), "a.gpx")
        val vm = viewModel()
        vm.awaitTrails(1)
        vm.onAction(LibraryAction.ExportAll)
        real { vm.state.first { it.exportedAll } }
        library.import(gpx("New loop", 60, 0.0002), "b.gpx")
        assertEquals(false, real { vm.state.first { it.trails?.size == 2 } }.exportedAll, "the copy lacks the new trail")
    }

    @Test
    fun aTrailMadeAvailableOfflineHoldsTheTerrainItsAnalysisAsksFor() = runTest {
        // East of the trail, the analysis' 46 km of terrain reaches a few hundred metres into the next
        // z10 tile column (its own padding and maths): the offline corridor must hold that tile too.
        library.import(gpx("Dolomites", 20, 0.0001, lon = 11.7073), "d.gpx")
        val id = viewModel().awaitTrails(1).trails!!.single().id
        val needs = RidgeLightPlugin.DESCRIPTOR.terrainNeeds
        val actions = TrailActions(library, offline, files, gateway) { points ->
            TerrainPlanner.tiles(needs, points.map { SnapshotPoint(it.distanceM, it.lat, it.lon, it.ele, it.part) })
                .mapTo(HashSet()) { TileKey(TileSets.mapterhorn.id, it.z, it.x, it.y) }
        }

        val offer = assertIs<OfflineOfferResult.Offer>(actions.offerOffline(id, "Dolomites"))
        val points = real { library.details(id) }!!.profile.points.map { SnapshotPoint(it.distanceM, it.lat, it.lon, it.ele, it.part) }
        val asked = TerrainPlanner.tiles(needs, points).map { TileKey(TileSets.mapterhorn.id, it.z, it.x, it.y) }
        assertEquals(emptyList(), asked - offer.pending.plan.tiles)
    }

    @Test
    fun deletingATrailAlreadyGoneStillRemovesItsOfflineMap() = runTest {
        val actions = TrailActions(library, offline, files, gateway) { emptySet() }
        val line = listOf(listOf(net.fernweh.core.geo.LatLon(46.59, 7.90), net.fernweh.core.geo.LatLon(46.60, 7.92)))
        offline.start(offline.planTrail(line), "Ghost", AreaKind.TRAIL, trailId = "ghost")
        real { offline.summary.first { s -> s?.areas?.size == 1 } }
        actions.delete("ghost")
        real { offline.summary.first { s -> s?.areas?.isEmpty() == true } }
    }
}
