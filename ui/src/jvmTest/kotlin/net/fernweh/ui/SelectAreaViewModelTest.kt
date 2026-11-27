package net.fernweh.ui

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import net.fernweh.maps.AreaDownloader
import net.fernweh.maps.AreaLayer
import net.fernweh.maps.Bounds
import net.fernweh.maps.CorridorLayer
import net.fernweh.maps.OfflineAreas
import net.fernweh.maps.OfflineSource
import net.fernweh.maps.TileSets
import net.fernweh.maps.TileStore
import net.fernweh.net.Gateway
import net.fernweh.net.HostRule
import net.fernweh.ui.map.SelectAreaViewModel
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class SelectAreaViewModelTest {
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
    }

    @Test
    fun aDoubleTapStartsOneDownload() = runTest {
        val vm = SelectAreaViewModel(offline, gateway).tracked()
        vm.onFrame(Bounds(7.88, 46.57, 7.94, 46.61))
        withContext(Dispatchers.Default) { withTimeout(10_000) { vm.state.first { it.canDownload } } }

        val first = assertNotNull(vm.claimDownload())
        assertNull(vm.claimDownload(), "the second tap gets nothing")
        withContext(Dispatchers.Default) {
            vm.download(first, "A")
            assertEquals(1, store.areas().size)
        }
    }
}
