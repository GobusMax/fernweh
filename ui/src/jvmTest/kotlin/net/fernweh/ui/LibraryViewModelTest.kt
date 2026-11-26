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
import net.fernweh.data.platformBlobFiles
import net.fernweh.ui.library.LibraryAction
import net.fernweh.ui.library.LibraryMessage
import net.fernweh.ui.library.LibraryViewModel
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun gpx(name: String, points: Int, step: Double) = buildString {
    append("""<gpx version="1.1"><trk><name>$name</name><trkseg>""")
    repeat(points) { append("""<trkpt lat="${46.0 + it * step}" lon="7.0"><ele>${500 + it}</ele></trkpt>""") }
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

    @BeforeTest
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun close() {
        Dispatchers.resetMain()
        db.close()
    }

    private suspend fun LibraryViewModel.awaitTrails(count: Int) = real { state.first { it.trails?.size == count } }

    @Test
    fun importsPickedFilesAndReportsOnce() = runTest {
        files.toPick = listOf(PickedFile("long.gpx", gpx("Long walk", 200, 0.0001)), PickedFile("notes.gpx", "hello".encodeToByteArray()))
        val vm = LibraryViewModel(library, inbox, files)
        val message = async { real { vm.messages.first() } }
        vm.onAction(LibraryAction.Import)
        assertEquals(listOf("Long walk"), vm.awaitTrails(1).trails!!.map { it.name })
        val summary = (message.await() as LibraryMessage.Imported).summary
        assertEquals(1, summary.imported)
        assertEquals(listOf("notes.gpx" to ImportProblem.NOT_GPX), summary.failed)
        assertEquals(null, inbox.pending.value, "shown once, then cleared")
    }

    @Test
    fun searchesSharesAndExports() = runTest {
        library.import(gpx("Long walk", 200, 0.0001), "a.gpx")
        library.import(gpx("Tiny loop", 3, 0.00001), "b.gpx")
        val vm = LibraryViewModel(library, inbox, files)
        val trails = vm.awaitTrails(2).trails!!
        vm.onAction(LibraryAction.Search("tiny"))
        assertEquals(listOf("Tiny loop"), real { vm.state.first { it.query == "tiny" && it.trails?.size == 1 } }.trails!!.map { it.name })

        val nothingLeft = async { real { vm.messages.first() } }
        vm.onAction(LibraryAction.Share(trails.single { it.name == "Tiny loop" }.id, safely = true))
        assertEquals(LibraryMessage.NothingLeftToShare, nothingLeft.await())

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
}
