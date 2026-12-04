package net.fernweh.ui

import androidx.room3.Room
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import net.fernweh.core.id.HybridClock
import net.fernweh.core.pace.PacePreset
import net.fernweh.data.FernwehDatabase
import net.fernweh.data.ImportResult
import net.fernweh.data.Library
import net.fernweh.data.Settings
import net.fernweh.data.buildLibraryDatabase
import net.fernweh.data.platformBlobFiles
import net.fernweh.maps.AreaDownloader
import net.fernweh.maps.AreaLayer
import net.fernweh.maps.CorridorLayer
import net.fernweh.maps.OfflineAreas
import net.fernweh.maps.OfflineSource
import net.fernweh.maps.TileSets
import net.fernweh.maps.TileStore
import net.fernweh.net.ConnectionProblem
import net.fernweh.net.Gateway
import net.fernweh.net.HostRule
import net.fernweh.ui.map.MapAction
import net.fernweh.ui.map.MapUiState
import net.fernweh.ui.map.MapViewModel
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A straight track north along 7° E; elevation rises [rise] m per point when given. */
private fun track(name: String, points: Int, lon: Double = 7.0, rise: Double? = 1.0) = buildString {
    append("""<gpx version="1.1"><trk><name>$name</name><trkseg>""")
    repeat(points) {
        val ele = rise?.let { r -> "<ele>${500 + it * r}</ele>" }.orEmpty()
        append("""<trkpt lat="${46.0 + it * 0.0001}" lon="$lon">$ele</trkpt>""")
    }
    append("</trkseg></trk></gpx>")
}.encodeToByteArray()

private val waypointsOnly =
    """<gpx version="1.1"><wpt lat="46.5" lon="7.5"><name>Hut</name></wpt><wpt lat="46.6" lon="7.6"><name>Peak</name></wpt></gpx>"""
        .encodeToByteArray()

private val rigiView = net.fernweh.ui.map.TrailView(
    details = net.fernweh.data.TrailDetails(
        summary = net.fernweh.data.TrailSummary("a", "Rigi", net.fernweh.data.Origin.IMPORT, 0, null, 7000.0, 19.0, 220.0, null),
        description = null,
        lines = emptyList(),
        profile = net.fernweh.core.track.Profile(emptyList()),
        waypoints = emptyList(),
    ),
    sections = emptyList(),
    estimate = net.fernweh.core.pace.TimeEstimate(7200.0, true, PacePreset.SIGNPOSTS.pace),
    offline = null,
)

/** Waits in real time: the database answers on its own threads, outside the test's virtual clock. */
private suspend fun <T> real(block: suspend () -> T): T =
    withContext(Dispatchers.Default.limitedParallelism(1)) { withTimeout(10_000) { block() } }

@OptIn(ExperimentalCoroutinesApi::class)
class MapViewModelTest {
    private val db = Room.inMemoryDatabaseBuilder<FernwehDatabase>().buildLibraryDatabase()
    private val library = Library(db, platformBlobFiles(Files.createTempDirectory("blobs").toString()), HybridClock { 1L }, { 1L })
    private val settings = Settings(db)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val gateway = Gateway(
        "Fernweh-Android/test",
        listOf(HostRule(TileSets.MAPTERHORN_HOST, "terrain")),
        MockEngine { respond(ByteArray(10), HttpStatusCode.OK) },
    )
    private val store = TileStore(Files.createTempDirectory("tiles").resolve("tiles.db").toString(), now = { 1L })
    private val terrainOnly = object : OfflineSource {
        override val layers = listOf(AreaLayer(TileSets.mapterhorn, 8..12))
        override fun corridorLayers(radiusMeters: Double) = layers.map { CorridorLayer(it.set, it.zooms, radiusMeters) }
        override suspend fun templates() = mapOf(TileSets.mapterhorn.id to TileSets.MAPTERHORN_TEMPLATE)
        override fun offlineResources() = emptyList<String>()
    }
    private val offline = OfflineAreas(store, terrainOnly, AreaDownloader(gateway, store), scope)
    private val actions = TrailActions(library, offline, NoFiles, gateway) { emptySet() }
    private val problem = MutableStateFlow<ConnectionProblem?>(null)

    private fun viewModel(initialTrailId: String? = null) = MapViewModel(library, settings, actions, problem, initialTrailId).tracked()

    private suspend fun import(bytes: ByteArray, name: String) = (library.import(bytes, name) as ImportResult.Imported).id

    private suspend fun MapViewModel.await(predicate: (MapUiState) -> Boolean) = real { state.first(predicate) }

    /** View models made by a test; their scopes end with it, before Main is reset. */
    private val created = mutableListOf<androidx.lifecycle.ViewModel>()

    private fun <T : androidx.lifecycle.ViewModel> T.tracked(): T = also { created += it }

    @BeforeTest
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun close() {
        // Cancelling only asks: a view model's coroutine waiting on the database finishes on Main
        // later, so wait for it before Main is reset.
        kotlinx.coroutines.runBlocking {
            withTimeout(10_000) { created.forEach { it.viewModelScope.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin() } }
        }
        scope.cancel()
        Dispatchers.resetMain()
        db.close()
    }

    @Test
    fun tappingOneTrailSelectsIt() = runTest {
        val id = import(track("Ridge", 100), "a.gpx")
        val vm = viewModel()
        vm.await { it.trails?.size == 1 }
        vm.onAction(MapAction.TapTrails(listOf(id)))
        assertEquals("Ridge", vm.await { it.selected != null }.selected!!.details.summary.name)
    }

    @Test
    fun tappingSeveralShowsWhatsHere() = runTest {
        val a = import(track("West", 50), "a.gpx")
        val b = import(track("East", 50, lon = 7.0001), "b.gpx")
        val vm = viewModel()
        vm.onAction(MapAction.TapTrails(listOf(b, a)))
        val here = vm.await { it.whatsHere != null }
        assertEquals(listOf("East", "West"), here.whatsHere!!.map { it.name })
        assertNull(here.selected)
        vm.onAction(MapAction.Select(a))
        assertNull(vm.await { it.selected != null }.whatsHere, "choosing one closes the list")
    }

    @Test
    fun selectedTrailHasSectionsAndEstimate() = runTest {
        val id = import(track("Climb", 200), "a.gpx")
        val vm = viewModel(initialTrailId = id)
        val view = vm.await { it.selected != null }.selected!!
        assertTrue(view.sections.isNotEmpty())
        assertTrue(view.estimate.usesElevation)
        assertTrue(view.estimate.movingSeconds > 0)
    }

    @Test
    fun waypointOnlyFileSelectsWithoutProfile() = runTest {
        val id = import(waypointsOnly, "huts.gpx")
        val vm = viewModel(initialTrailId = id)
        val view = vm.await { it.selected != null }.selected!!
        assertTrue(view.sections.isEmpty())
        assertFalse(view.estimate.usesElevation)
        assertEquals(2, view.details.waypoints.size)
    }

    @Test
    fun deletingTheSelectedTrailClearsTheSelection() = runTest {
        val id = import(track("Gone soon", 50), "a.gpx")
        val vm = viewModel(initialTrailId = id)
        vm.await { it.selected != null }
        vm.onAction(MapAction.Delete)
        val after = vm.await { it.selected == null && it.trails?.isEmpty() == true }
        assertNull(after.selectedId)
        assertEquals(TrailMessage.Deleted("Gone soon"), real { vm.messages.first() }, "deleting says what was deleted")
    }

    @Test
    fun restoringAGoneTrailSelectsNothing() = runTest {
        val vm = viewModel(initialTrailId = "gone")
        val state = vm.await { !it.loadingSelection && it.trails != null }
        assertNull(state.selected)
        assertNull(state.selectedId)
    }

    @Test
    fun changingPaceRecomputesTheEstimate() = runTest {
        val id = import(track("Climb", 200), "a.gpx")
        val vm = viewModel(initialTrailId = id)
        val signposts = vm.await { it.selected?.estimate?.pace == PacePreset.SIGNPOSTS.pace }.selected!!.estimate.movingSeconds
        settings.setPace(PacePreset.RELAXED.pace)
        val relaxed = vm.await { it.selected?.estimate?.pace == PacePreset.RELAXED.pace }.selected!!.estimate.movingSeconds
        assertEquals(signposts * 1.2, relaxed, 1e-6)
    }

    @Test
    fun aTrailsOwnPaceWinsOverTheDefaultUntilReset() = runTest {
        val id = import(track("Climb", 200), "a.gpx")
        val vm = viewModel(initialTrailId = id)
        vm.await { it.selected?.estimate?.pace == PacePreset.SIGNPOSTS.pace }
        vm.onAction(MapAction.SetPace(PacePreset.FAST.pace))
        assertEquals(PacePreset.FAST.pace, vm.await { it.selected?.estimate?.pace == PacePreset.FAST.pace }.selected!!.trailPace)
        settings.setPace(PacePreset.LEISURELY.pace)
        val still = vm.await { it.pace == PacePreset.LEISURELY.pace && it.selected != null }.selected!!
        assertEquals(PacePreset.FAST.pace, still.estimate.pace, "a new default doesn't change a trail's own pace")
        vm.onAction(MapAction.SetPace(null))
        assertNull(vm.await { it.selected?.estimate?.pace == PacePreset.LEISURELY.pace }.selected!!.trailPace)
    }

    @Test
    fun estimateAtAnyPaceForTheChoice() = runTest {
        val id = import(track("Climb", 200), "a.gpx")
        val view = viewModel(initialTrailId = id).await { it.selected != null }.selected!!
        assertEquals(view.estimate.movingSeconds * 1.2, view.estimateAt(PacePreset.RELAXED.pace).movingSeconds, 1e-6)
    }

    @Test
    fun aClosingSheetOnlyClearsWhatItShowed() {
        val loadingB = MapUiState(selectedId = "b", loadingSelection = true)
        assertFalse(loadingB.closesOnHide, "a trail picked while the sheet slides shut stays picked")
        assertTrue(MapUiState(selectedId = "a", selected = rigiView).closesOnHide)
        assertTrue(MapUiState(whatsHere = emptyList()).closesOnHide)
    }

    @Test
    fun theTrailsOwnHeightOnlyWhileItsSheetIsShown() {
        assertTrue(MapUiState(selectedId = "a", selected = rigiView).showsTrail)
        val listShown = MapUiState(selectedId = "a", selected = rigiView, whatsHere = emptyList())
        assertFalse(listShown.showsTrail, "the list of trails has its own height")
    }

    @Test
    fun tapOnSelectedMovesCursor() = runTest {
        val id = import(track("Ridge", 100), "a.gpx")
        val vm = viewModel(initialTrailId = id)
        val view = vm.await { it.selected != null }.selected!!
        val middle = view.details.profile.points[50]
        vm.onAction(MapAction.TapSelected(middle.lat, middle.lon))
        assertEquals(middle.distanceM, vm.await { it.cursorM != null }.cursorM!!, 1.0)
    }
}

private object NoFiles : PlatformFiles {
    override suspend fun pickGpx() = emptyList<PickedFile>()
    override suspend fun share(fileName: String, mimeType: String, bytes: ByteArray) = Unit
    override suspend fun save(fileName: String, mimeType: String, bytes: ByteArray) = false
}
