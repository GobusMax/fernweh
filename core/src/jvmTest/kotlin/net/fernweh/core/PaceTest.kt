package net.fernweh.core

import net.fernweh.core.geo.LatLon
import net.fernweh.core.geo.Simplify
import net.fernweh.core.gpx.GpxPoint
import net.fernweh.core.pace.Din33466
import net.fernweh.core.pace.PacePreset
import net.fernweh.core.track.Profile
import net.fernweh.core.track.Sections
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val LAT = 46.6
private val METRES_PER_DEGREE_LON = 111_320.0 * cos(Math.toRadians(LAT))

/** A straight eastward track of [lengthM] metres whose elevation rises linearly by [riseM]. */
private fun track(lengthM: Double, riseM: Double?, stepM: Double = 10.0): Profile {
    val points = generateSequence(0.0) { it + stepM }.takeWhile { it <= lengthM + 1e-9 }
        .map { d -> GpxPoint(LAT, 7.9 + d / METRES_PER_DEGREE_LON, riseM?.let { 1000.0 + it * d / lengthM }) }.toList()
    return Profile.of(listOf(points))
}

private fun seconds(profile: Profile, pace: PacePreset = PacePreset.SIGNPOSTS) =
    Din33466.estimate(profile, Sections.of(profile), pace)

class PaceTest {
    @Test
    fun flatFourKilometresTakeAnHour() {
        assertEquals(3600.0, seconds(track(4000.0, 0.0)).movingSeconds, 15.0)
    }

    @Test
    fun steepKilometreUsesTheLargerPlusHalfTheSmaller() {
        // Vertical 1 h (300 m up), horizontal 0.25 h: 1 h + 0.125 h.
        assertEquals(4050.0, seconds(track(1000.0, 300.0)).movingSeconds, 15.0)
    }

    @Test
    fun descentCountsAtFiveHundredMetresPerHour() {
        assertEquals(4050.0, seconds(track(1000.0, -500.0)).movingSeconds, 15.0)
    }

    @Test
    fun paceScalesEverything() {
        val profile = track(1000.0, 300.0)
        assertEquals(seconds(profile).movingSeconds * 0.75, seconds(profile, PacePreset.FAST).movingSeconds, 1e-6)
        assertEquals(listOf(0.75, 0.9, 1.0, 1.2, 1.4), PacePreset.entries.map { it.factor })
    }

    @Test
    fun withoutElevationOnlyDistanceCounts() {
        val estimate = seconds(track(2000.0, null))
        assertEquals(1800.0, estimate.movingSeconds, 10.0)
        assertFalse(estimate.usesElevation)
        assertTrue(seconds(track(2000.0, 100.0)).usesElevation)
    }

    @Test
    fun rdpDropsCollinearPoints() {
        val straight = (0 until 100).map { LatLon(LAT, 7.9 + it * 0.0001) }
        assertEquals(listOf(straight.first(), straight.last()), Simplify.rdp(straight, 10.0))
    }

    @Test
    fun rdpKeepsRealBends() {
        // Zigzag: 200 m east per leg, alternating 50 m north and back.
        val dLat = 50.0 / 111_320.0
        val corners = (0..6).map { i -> LatLon(LAT + if (i % 2 == 0) 0.0 else dLat, 7.9 + i * 200.0 / METRES_PER_DEGREE_LON) }
        val dense = corners.zipWithNext { a, b ->
            (0 until 20).map { t -> LatLon(a.lat + (b.lat - a.lat) * t / 20, a.lon + (b.lon - a.lon) * t / 20) }
        }.flatten() + corners.last()
        assertEquals(corners, Simplify.rdp(dense, 10.0))
    }
}
