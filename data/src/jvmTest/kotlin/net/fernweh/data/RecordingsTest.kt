package net.fernweh.data

import androidx.room3.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import net.fernweh.core.gpx.GpxReader
import net.fernweh.core.id.HybridClock
import net.fernweh.core.record.GpsFix
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecordingsTest {
    private val dir = Files.createTempDirectory("recordings")
    private val dbPath = dir.resolve("library.db").toString()
    private var clock = 1_000_000L
    private val opened = mutableListOf<FernwehDatabase>()

    private fun open(): Pair<Recordings, Library> {
        val db = Room.databaseBuilder<FernwehDatabase>(dbPath).buildLibraryDatabase().also { opened += it }
        val library = Library(db, platformBlobFiles(dir.resolve("blobs").toString()), HybridClock { clock }, { clock })
        return Recordings(db, library) { clock } to library
    }

    @AfterTest
    fun close() = opened.forEach { it.close() }

    /** About [northM] metres north of a start point, at the current clock. */
    private fun fix(northM: Double, ele: Double? = 1500.0) = GpsFix(46.5 + northM / 111_195.0, 7.9, ele, clock, 5.0)

    @Test
    fun startAppendPauseResume() = runTest {
        val (recordings, _) = open()
        val id = recordings.start()
        recordings.append(fix(0.0), newSegment = false)
        clock += 60_000
        recordings.append(fix(100.0), newSegment = false)
        recordings.pause()
        val paused = recordings.active.first()!!
        assertEquals(RecordingState.PAUSED, paused.state)
        assertEquals(60_000L, paused.activeMs, "the closed segment's time")
        assertNull(paused.segmentStartedAt)
        clock += 600_000
        recordings.resume()
        val resumed = recordings.active.first()!!
        assertEquals(RecordingState.RECORDING, resumed.state)
        assertEquals(1, resumed.segment)
        assertEquals(clock, resumed.segmentStartedAt)
        recordings.append(fix(200.0), newSegment = false)
        val points = recordings.points(id).first()
        assertEquals(listOf(0, 0, 1), points.map { it.segment })
        assertEquals(2, points.parts().size)
    }

    @Test
    fun finishWritesOneSegmentPerPart() = runTest {
        val (recordings, library) = open()
        recordings.start()
        recordings.append(fix(0.0), newSegment = false)
        clock += 30_000
        recordings.append(fix(50.0), newSegment = false)
        recordings.pause()
        clock += 60_000
        recordings.resume()
        recordings.append(fix(100.0), newSegment = false)
        clock += 30_000
        recordings.append(fix(150.0), newSegment = false)
        recordings.pause()
        val trailId = assertNotNull(recordings.finish("Hike 1 Dec, 14:32"))
        val summary = library.summary(trailId).first()!!
        assertEquals(Origin.RECORDING, summary.origin)
        assertEquals("Hike 1 Dec, 14:32", summary.name)
        assertEquals(60_000L, summary.durationMs, "pauses don't count")
        val gpx = GpxReader.read(assertIs<ExportResult.Gpx>(library.export(trailId, shareSafely = false)).bytes)
        assertEquals(listOf(2, 2), gpx.tracks.single().segments.map { it.points.size })
        assertNull(recordings.active.first(), "the recording is done")
    }

    @Test
    fun finishingWithoutPointsLeavesNoTrail() = runTest {
        val (recordings, library) = open()
        recordings.start()
        recordings.pause()
        assertNull(recordings.finish("Nothing"))
        assertNull(recordings.active.first())
        assertTrue(library.trails("", SortOrder.NEWEST).first().isEmpty())
    }

    @Test
    fun discardRemovesEverything() = runTest {
        val (recordings, library) = open()
        val id = recordings.start()
        recordings.append(fix(0.0), newSegment = false)
        recordings.pause()
        recordings.discard()
        assertNull(recordings.active.first())
        assertTrue(recordings.points(id).first().isEmpty())
        assertTrue(library.trails("", SortOrder.NEWEST).first().isEmpty())
    }

    @Test
    fun aNewInstanceSeesTheRecordingAndItsPoints() = runTest {
        val (first, _) = open()
        val id = first.start()
        first.append(fix(0.0), newSegment = false)
        clock += 10_000
        first.append(fix(20.0), newSegment = false)
        // The app's process dies; a new one opens the same database.
        val (second, _) = open()
        val active = second.active.first()!!
        assertEquals(id, active.id)
        assertEquals(RecordingState.RECORDING, active.state)
        assertEquals(2, second.points(id).first().size)
        assertEquals(clock, second.lastPoint()?.time)
    }

    @Test
    fun aNewSegmentAfterAGpsGap() = runTest {
        val (recordings, _) = open()
        val id = recordings.start()
        recordings.append(fix(0.0), newSegment = false)
        clock += 120_000
        recordings.append(fix(500.0), newSegment = true)
        assertEquals(listOf(0, 1), recordings.points(id).first().map { it.segment })
        assertEquals(1, recordings.active.first()!!.segment)
    }

    @Test
    fun appendWithoutRecordingIsIgnored() = runTest {
        val (recordings, _) = open()
        recordings.append(fix(0.0), newSegment = false)
        assertNull(recordings.active.first())
        val id = recordings.start()
        recordings.pause()
        recordings.append(fix(10.0), newSegment = false)
        assertTrue(recordings.points(id).first().isEmpty(), "paused: no points")
    }

    @Test
    fun resumingAfterAnInterruptionDoesntCountTheOutage() = runTest {
        val (first, _) = open()
        first.start()
        first.append(fix(0.0), newSegment = false)
        clock += 1_800_000
        first.append(fix(500.0), newSegment = false)
        clock += 12_600_000 // the app's process was gone for 3.5 h
        val (second, _) = open()
        second.resume()
        val resumed = second.active.first()!!
        assertEquals(1_800_000L, resumed.activeMs, "recording time ends with the last point before the interruption")
        assertEquals(1, resumed.segment)
    }

    @Test
    fun aPauseDuringASegmentChangeStaysPaused() = kotlinx.coroutines.runBlocking {
        val (recordings, _) = open()
        repeat(30) { round ->
            recordings.start()
            recordings.append(fix(round * 10.0), newSegment = false)
            kotlinx.coroutines.coroutineScope {
                launch(kotlinx.coroutines.Dispatchers.Default) { recordings.append(fix(round * 10.0 + 5.0), newSegment = true) }
                launch(kotlinx.coroutines.Dispatchers.Default) { recordings.pause() }
            }
            assertEquals(RecordingState.PAUSED, recordings.active.first()!!.state, "round $round")
            recordings.discard()
        }
    }
}
