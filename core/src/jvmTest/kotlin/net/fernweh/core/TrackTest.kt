package net.fernweh.core

import kotlinx.coroutines.test.runTest
import net.fernweh.core.geo.Geo
import net.fernweh.core.gpx.GpxPoint
import net.fernweh.core.gpx.GpxReader
import net.fernweh.core.id.HybridClock
import net.fernweh.core.id.Uuid7
import net.fernweh.core.share.ShareSafely
import net.fernweh.core.track.TrackCodec
import net.fernweh.core.track.TrackStats
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrackTest {
    @Test
    fun codecRoundTripsWithinItsPrecision() {
        for (name in listOf("garmin.gpx", "rigi.gpx", "osmand.gpx", "lauterbrunnen-synthetic.gpx")) {
            val parts = GpxReader.read(fixture(name)).tracks.flatMap { t -> t.segments.map { s -> s.points.map { it.copy(rest = null) } } }
            val decoded = TrackCodec.decode(TrackCodec.encode(parts))
            assertEquals(parts.map { it.size }, decoded.map { it.size }, name)
            for ((a, b) in parts.flatten().zip(decoded.flatten())) {
                assertTrue(Geo.distance(a.lat, a.lon, b.lat, b.lon) < 0.02, "$name: $a vs $b")
                assertEquals(a.ele?.let { Math.round(it * 100) }, b.ele?.let { Math.round(it * 100) })
                assertEquals(a.time, b.time)
            }
        }
    }

    @Test
    fun codecIsCompact() {
        val parts = listOf(GpxReader.read(fixture("lauterbrunnen-synthetic.gpx")).tracks.single().segments.single().points)
        val bytes = TrackCodec.encode(parts)
        assertTrue(bytes.size < parts.single().size * 8, "${bytes.size} bytes for ${parts.single().size} points")
    }

    @Test
    fun statsCountClimbsAboveTheThresholdOnly() {
        fun p(ele: Double, i: Int) = GpxPoint(46.0 + i * 0.0001, 7.0, ele, 1_000L * i)
        // Noise of +-2 m around a 100 m climb, then a 40 m descent.
        val eles = listOf(500.0, 502.0, 500.0, 520.0, 518.0, 560.0, 600.0, 598.0, 600.0, 580.0, 560.0)
        val stats = TrackStats.of(listOf(eles.mapIndexed { i, e -> p(e, i) }))
        assertEquals(100.0, stats.ascentM)
        assertEquals(40.0, stats.descentM)
        assertEquals(10_000L, stats.durationMs)
        assertEquals(11, stats.pointCount)
        assertTrue(stats.distanceM in 100.0..120.0, "${stats.distanceM}")
    }

    @Test
    fun statsWithoutElevationOrTimeSayUnknown() {
        val stats = TrackStats.of(listOf(listOf(GpxPoint(46.0, 7.0), GpxPoint(46.001, 7.0))))
        assertNull(stats.ascentM)
        assertNull(stats.durationMs)
    }

    @Test
    fun shareSafelyHidesTheEndsAndPersonalData() {
        val doc = GpxReader.read(fixture("garmin.gpx")).let { d ->
            // Stretch the Garmin track to about 2 km so there is something left after trimming.
            val t = d.tracks.single()
            val pts = (0 until 200).map { i -> t.segments.single().points[i % 4].copy(lat = 46.59 + i * 0.0001) }
            d.copy(tracks = listOf(t.copy(segments = listOf(t.segments.single().copy(points = pts)))))
        }
        val safe = ShareSafely.apply(doc, Random(1))!!
        val original = doc.tracks.single().segments.single().points
        val kept = safe.tracks.single().segments.flatMap { it.points }
        assertTrue(kept.isNotEmpty())
        // No kept point is within the minimum radius of the hidden start or end, in a straight line.
        for (p in kept) {
            assertTrue(Geo.distance(original.first().lat, original.first().lon, p.lat, p.lon) > ShareSafely.TRIM_M, "$p near start")
            assertTrue(Geo.distance(original.last().lat, original.last().lon, p.lat, p.lon) > ShareSafely.TRIM_M, "$p near end")
        }
        assertTrue(kept.all { it.time == null && it.rest == null })
        assertEquals("Fernweh", safe.creator)
        assertNull(safe.metadata?.rest, "no author, link or time")
        assertNull(safe.tracks.single().rest)
    }

    @Test
    fun shareSafelyCutsALoopThatPassesHomeAgain() {
        // Out 1.1 km north, back home, out 1.1 km east: the middle visit home must disappear too.
        val north = (0..100).map { GpxPoint(46.0 + it * 0.0001, 7.0) }
        val back = north.reversed()
        val east = (0..100).map { GpxPoint(46.0, 7.0 + it * 0.00015) }
        val doc = net.fernweh.core.gpx.GpxDocument(
            tracks = listOf(net.fernweh.core.gpx.GpxTrack(segments = listOf(net.fernweh.core.gpx.GpxSegment(north + back + east)))),
        )
        val kept = ShareSafely.apply(doc, Random(5))!!.tracks.single().segments
        assertTrue(kept.size >= 2, "split where the track passes home")
        assertTrue(kept.flatMap { it.points }.all { Geo.distance(46.0, 7.0, it.lat, it.lon) > ShareSafely.TRIM_M })
    }

    @Test
    fun shareSafelyDropsWaypointsNearTheHiddenEndsAndRefusesShortTracks() {
        val osmand = GpxReader.read(fixture("osmand.gpx"))
        val safe = ShareSafely.apply(osmand, Random(2))
        // "Start" sits on the first track point; the hut is the end of day 1 but the start of day 2.
        assertTrue(safe == null || "Start" !in safe.waypoints.map { it.name })
        val tiny = osmand.copy(tracks = listOf(osmand.tracks[1].copy(segments = listOf(osmand.tracks[1].segments[0].copy(
            points = listOf(GpxPoint(46.0, 7.0), GpxPoint(46.0001, 7.0)),
        )))), routes = emptyList())
        assertNull(ShareSafely.apply(tiny, Random(3)))
    }

    @Test
    fun idsAreUuid7AndClockStampsIncrease() = runTest {
        val id = Uuid7.next(1_782_041_400_000L, Random(4))
        assertTrue(Regex("[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}").matches(id), id)
        assertTrue(Uuid7.next(1_000L) < Uuid7.next(2_000L))
        var now = 5_000L
        val clock = HybridClock { now }
        val a = clock.next()
        now = 4_000L // the wall clock steps back
        val b = clock.next()
        assertTrue(b > a)
        assertEquals(5_000L, HybridClock.millisOf(a))
    }

    @Test
    fun durationIsTheSumOfPartSpans() {
        val morning = listOf(GpxPoint(46.0, 7.0, time = 0L), GpxPoint(46.001, 7.0, time = 600_000L))
        val afternoon = listOf(GpxPoint(46.002, 7.0, time = 7_800_000L), GpxPoint(46.003, 7.0, time = 8_400_000L))
        assertEquals(1_200_000L, TrackStats.of(listOf(morning, afternoon)).durationMs, "the gap between parts isn't walking")
        assertEquals(0L, TrackStats.of(listOf(morning, afternoon)).startedAt)
    }
}
