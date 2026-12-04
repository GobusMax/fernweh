package net.fernweh.data

import androidx.room3.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import net.fernweh.core.gpx.GpxReader
import net.fernweh.core.gpx.GpxWriter
import net.fernweh.core.id.HybridClock
import net.fernweh.core.pace.Pace
import net.fernweh.core.pace.PacePreset
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.util.zip.ZipInputStream
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun fixture(name: String): ByteArray = requireNotNull(LibraryTest::class.java.getResource("/gpx/$name")) { name }.readBytes()

class LibraryTest {
    private val blobDir = Files.createTempDirectory("blobs").toFile()
    private val db = Room.inMemoryDatabaseBuilder<FernwehDatabase>().buildLibraryDatabase()
    private var time = 1_782_000_000_000L
    private val library = Library(db, platformBlobFiles(blobDir.path), HybridClock { time }, { time++ }, Random(7))

    @AfterTest
    fun close() {
        db.close()
        blobDir.deleteRecursively()
    }

    private suspend fun import(name: String) = assertIs<ImportResult.Imported>(library.import(fixture(name), name))

    @Test
    fun importsAndListsWithStatistics() = runTest {
        import("osmand.gpx")
        import("garmin.gpx")
        val trails = library.trails().first()
        assertEquals(listOf("Morning hike & coffee", "Two-day tour").sorted(), trails.map { it.name }.sorted())
        val tour = trails.single { it.name == "Two-day tour" }
        assertTrue(tour.distanceM > 3_000, "${tour.distanceM}")
        // Climbs within segments only: 800->1000 and 1100->1640; the gap between segments is not climbed.
        assertEquals(740.0, tour.ascentM)
        assertEquals(440.0, tour.descentM)
        assertEquals(30_000L, trails.single { it.origin == Origin.IMPORT && it.name.startsWith("Morning") }.durationMs)
    }

    @Test
    fun theSameFileIsImportedOnce() = runTest {
        val first = import("rigi.gpx")
        val again = assertIs<ImportResult.AlreadyThere>(library.import(fixture("rigi.gpx"), "copy.gpx"))
        assertEquals(first.id, again.id)
        assertEquals(1, library.trails().first().size)
    }

    @Test
    fun refusesWhatIsNotATrack() = runTest {
        assertEquals(ImportResult.Failed(ImportProblem.NOT_GPX), library.import("hello".encodeToByteArray(), "x.txt"))
        assertEquals(ImportResult.Failed(ImportProblem.NO_POINTS), library.import("<gpx version=\"1.1\"/>".encodeToByteArray(), "e.gpx"))
        assertEquals(
            ImportResult.Failed(ImportProblem.BAD_COORDINATES),
            library.import("<gpx version=\"1.1\"><wpt lat=\"99\" lon=\"1\"/></gpx>".encodeToByteArray(), "b.gpx"),
        )
    }

    @Test
    fun storesDocumentsLosslessly() = runTest {
        for (name in listOf("osmand.gpx", "garmin.gpx", "rigi.gpx", "gpx10.gpx")) {
            val id = import(name).id
            val parsed = GpxReader.read(fixture(name))
            assertEquals(GpxWriter.write(parsed), GpxWriter.write(library.document(id)!!), name)
        }
    }

    @Test
    fun searchesByWordPrefixesIgnoringAccents() = runTest {
        val rigi = import("rigi.gpx").id
        import("osmand.gpx")
        assertEquals(listOf(rigi), library.trails("panoram").first().map { it.id })
        assertEquals(listOf("Two-day tour"), library.trails("two TOUR").first().map { it.name })
        library.rename(rigi, "Höhenweg Rigi")
        assertEquals(listOf(rigi), library.trails("hohenweg").first().map { it.id })
        assertTrue(library.trails("nothing").first().isEmpty())
        assertTrue(library.trails("\"").first().size == 2, "a lone quote means no filter")
    }

    @Test
    fun sortsByNameDistanceAndAscent() = runTest {
        import("lauterbrunnen-synthetic.gpx")
        import("osmand.gpx")
        import("gpx10.gpx")
        val byName = library.trails(sort = SortOrder.NAME).first().map { it.name }
        assertEquals(listOf("Lauterbrunnen loop", "Old style", "Two-day tour"), byName)
        val longest = library.trails(sort = SortOrder.LONGEST).first().map { it.distanceM }
        assertEquals(longest.sortedDescending(), longest)
        assertEquals("Two-day tour", library.trails(sort = SortOrder.MOST_ASCENT).first().first().name)
    }

    @Test
    fun exportsTheOriginalUntilEditedThenWritesFresh() = runTest {
        val id = import("garmin.gpx").id
        val original = assertIs<ExportResult.Gpx>(library.export(id, shareSafely = false))
        assertContentEquals(fixture("garmin.gpx"), original.bytes)
        assertEquals("Morning hike & coffee.gpx", original.fileName)
        library.rename(id, "Kaffee-Runde")
        val edited = assertIs<ExportResult.Gpx>(library.export(id, shareSafely = false))
        val doc = GpxReader.read(edited.bytes)
        assertEquals("Kaffee-Runde", doc.metadata?.name)
        assertTrue("<ns3:hr>92</ns3:hr>" in edited.bytes.decodeToString(), "extensions survive an edit")
        assertEquals("Kaffee-Runde.gpx", edited.fileName)
    }

    @Test
    fun sharesSafely() = runTest {
        val rigi = import("rigi.gpx").id
        val safe = assertIs<ExportResult.Gpx>(library.export(rigi, shareSafely = true))
        val doc = GpxReader.read(safe.bytes)
        assertTrue(doc.tracks.flatMap { it.segments }.flatMap { it.points }.all { it.time == null && it.rest == null })
        assertNull(doc.metadata?.rest, "no links, author or time")
        // The Garmin track is about 120 m long: nothing is left outside the hidden circles.
        assertEquals(ExportResult.NothingLeft, library.export(import("garmin.gpx").id, shareSafely = true))
    }

    @Test
    fun deletesLeaveATombstoneAndFreeTheOriginal() = runTest {
        val id = import("rigi.gpx").id
        assertEquals(1, blobDir.walk().count { it.isFile })
        library.delete(id)
        assertTrue(library.trails().first().isEmpty())
        assertNull(library.document(id))
        assertEquals(0, blobDir.walk().count { it.isFile })
        assertIs<ImportResult.Imported>(library.import(fixture("rigi.gpx"), "rigi.gpx"), "can be imported again")
    }

    @Test
    fun exportsAndDeletesEverything() = runTest {
        import("rigi.gpx")
        import("osmand.gpx")
        val names = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(library.exportAll())).use { zip ->
            while (true) names += (zip.nextEntry ?: break).name
        }
        val rigiFile = "trails/Rigi-Panoramaweg (winter hiking trail 570, Rigi).gpx"
        assertEquals(listOf("library.json", rigiFile, "trails/Two-day tour.gpx"), names)
        library.deleteAll()
        assertTrue(library.trails().first().isEmpty())
        assertTrue(!blobDir.exists() || blobDir.walk().none { it.isFile })
    }

    @Test
    fun buildsSearchQueries() {
        assertEquals("\"lauter\"* \"wen\"*", Library.ftsQuery("  lauter   wen "))
        assertNull(Library.ftsQuery("  "))
    }

    @Test
    fun trailLinesListEveryTrailSimplified() = runTest {
        import("lauterbrunnen-synthetic.gpx")
        val line = library.trailLines().first().single()
        val original = library.document(line.id)!!.lines().first()
        val drawn = line.lines.single()
        assertTrue(drawn.size < original.size, "${drawn.size} < ${original.size}")
        assertEquals(original.first(), drawn.first())
        assertEquals(original.last(), drawn.last())
        assertEquals("Lauterbrunnen loop", line.name)
    }

    @Test
    fun detailsHaveProfileAndWaypoints() = runTest {
        val loop = import("lauterbrunnen-synthetic.gpx").id
        val details = library.details(loop)!!
        assertEquals(details.summary.distanceM, details.profile.lengthM, 1.0)
        assertTrue(!details.profile.hasElevation, "the synthetic loop has no <ele>")
        assertTrue(library.details(import("rigi.gpx").id)!!.profile.hasElevation)
        val tour = import("osmand.gpx").id
        assertEquals(2, library.details(tour)!!.waypoints.size)
    }

    @Test
    fun detailsOfADeletedTrailAreNull() = runTest {
        val id = import("rigi.gpx").id
        library.delete(id)
        assertNull(library.details(id))
        assertNull(library.details("no-such-trail"))
    }

    @Test
    fun trailLinesFollowDeletes() = runTest {
        val id = import("rigi.gpx").id
        assertEquals(1, library.trailLines().first().size)
        library.delete(id)
        assertEquals(0, library.trailLines().first().size)
    }

    @Test
    fun summariesKeepOrderAndSkipUnknown() = runTest {
        val a = import("rigi.gpx").id
        val b = import("osmand.gpx").id
        assertEquals(listOf(b, a), library.summaries(listOf(b, "gone", a)).map { it.id })
    }

    @Test
    fun paceIsKeptPerTrailUntilReset() = runTest {
        val rigi = import("rigi.gpx").id
        assertNull(library.summary(rigi).first()?.pace, "a new trail walks at the default pace")
        library.setPace(rigi, PacePreset.RELAXED.pace)
        assertEquals(PacePreset.RELAXED.pace, library.summary(rigi).first()?.pace)
        assertEquals(PacePreset.RELAXED.pace, library.details(rigi)?.summary?.pace)
        library.setPace(rigi, Pace(1.35))
        assertEquals(Pace(1.35), library.summary(rigi).first()?.pace, "any factor, not only presets")
        library.setPace(rigi, null)
        assertNull(library.summary(rigi).first()?.pace)
    }

    @Test
    fun renameOnlyIfStillNamed() = runTest {
        val rigi = import("rigi.gpx").id
        val auto = library.summary(rigi).first()!!.name
        library.rename(rigi, "Rigi Kaltbad", onlyIfNamed = auto)
        assertEquals("Rigi Kaltbad", library.summary(rigi).first()!!.name)
        library.rename(rigi, "Somewhere else", onlyIfNamed = auto)
        assertEquals("Rigi Kaltbad", library.summary(rigi).first()!!.name, "a name changed meanwhile stays")
    }
}
