package net.fernweh.core

import net.fernweh.core.gpx.GpxPoint
import net.fernweh.core.track.Profile
import net.fernweh.core.track.SectionKind
import net.fernweh.core.track.Sections
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Points along 46.6° N, eastwards; [ele] gives the elevation at a distance in metres (null: none). */
private fun line(fromM: Double, toM: Double, stepM: Double = 10.0, ele: (Double) -> Double?): List<GpxPoint> {
    val metresPerDegree = 111_320.0 * cos(Math.toRadians(LAT))
    return generateSequence(fromM) { it + stepM }.takeWhile { it <= toM + 1e-9 }
        .map { d -> GpxPoint(LAT, LON + d / metresPerDegree, ele(d)) }.toList()
}

private const val LAT = 46.6
private const val LON = 7.9

/** 1 km flat at 500 m, 1 km rising to 600 m, 1 km falling back to 500 m. */
private fun flatClimbDescent(d: Double): Double = when {
    d <= 1000 -> 500.0
    d <= 2000 -> 500.0 + (d - 1000) / 10
    else -> 600.0 - (d - 2000) / 10
}

class ProfileTest {
    @Test
    fun distanceAndInterpolationStayWithinParts() {
        val first = line(0.0, 1000.0) { 500.0 }
        val second = line(11_000.0, 12_000.0) { 500.0 }
        val profile = Profile.of(listOf(first, second))
        assertEquals(2000.0, profile.lengthM, 20.0)
        assertEquals(0, profile.at(profile.points.first { it.part == 1 }.distanceM).part)
        assertEquals(1, profile.at(profile.points.first { it.part == 1 }.distanceM + 0.1).part)
        val gap = line(6000.0, 6000.0) { null }.single()
        assertEquals(first.size - 1, profile.points.indexOfLast { it.part == 0 })
        assertEquals(profile.points.last { it.part == 0 }.distanceM, profile.nearest(gap.lat, gap.lon), 1.0)
    }

    @Test
    fun sectionsFindClimbDescentAndFlat() {
        val sections = Sections.of(Profile.of(listOf(line(0.0, 3000.0, ele = ::flatClimbDescent))))
        assertEquals(listOf(SectionKind.FLAT, SectionKind.CLIMB, SectionKind.DESCENT), sections.map { it.kind })
        val climb = sections[1]
        assertEquals(100.0, climb.ascentM, 1.0)
        assertEquals(10.0, climb.gradePercent, 0.2)
        assertEquals(0.0, sections.first().fromM, 1e-9)
        assertEquals(Profile.of(listOf(line(0.0, 3000.0, ele = ::flatClimbDescent))).lengthM, sections.last().toM, 1e-9)
    }

    @Test
    fun noiseAndShortBumpsDoNotMakeSections() {
        val noisy = line(0.0, 2000.0) { d ->
            val noise = if ((d / 10).toInt() % 2 == 0) 3.0 else -3.0
            val bump = if (d in 900.0..1050.0) 20.0 * (1 - kotlin.math.abs(d - 975) / 75) else 0.0
            500.0 + noise + bump
        }
        val sections = Sections.of(Profile.of(listOf(noisy)))
        assertEquals(listOf(SectionKind.FLAT), sections.map { it.kind })
    }

    @Test
    fun pointsWithoutElevationAreSkipped() {
        val holes = line(0.0, 3000.0) { d -> if ((d / 10).toInt() % 3 == 0) null else flatClimbDescent(d) }
        val sections = Sections.of(Profile.of(listOf(holes)))
        assertEquals(listOf(SectionKind.FLAT, SectionKind.CLIMB, SectionKind.DESCENT), sections.map { it.kind })
    }

    @Test
    fun noElevationGivesNoSections() {
        val profile = Profile.of(listOf(line(0.0, 1000.0) { null }))
        assertFalse(profile.hasElevation)
        assertTrue(Sections.of(profile).isEmpty())
    }

    @Test
    fun tinyTrailGivesOneSection() {
        val sections = Sections.of(Profile.of(listOf(line(0.0, 80.0) { d -> 500.0 + d / 40 })))
        assertEquals(listOf(SectionKind.FLAT), sections.map { it.kind })
    }
}
