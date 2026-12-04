package net.fernweh.ui.analysis

import net.fernweh.core.track.ProfilePoint
import net.fernweh.designsystem.DataClass
import net.fernweh.designsystem.DataPalette
import net.fernweh.designsystem.DataPattern
import net.fernweh.core.geo.LatLon
import net.fernweh.plugin.api.AnalysisResult
import net.fernweh.plugin.api.ClassedStretch
import net.fernweh.plugin.api.DataColour
import net.fernweh.plugin.api.LegendEntry
import net.fernweh.plugin.api.LinePattern
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AnalysisDrawingTest {
    // Two parts: 0–200 m (three points), then 200–300 m.
    private val points = listOf(
        ProfilePoint(0.0, 47.0, 8.0, null, 0),
        ProfilePoint(100.0, 47.0, 8.1, null, 0),
        ProfilePoint(200.0, 47.0, 8.2, null, 0),
        ProfilePoint(200.0, 47.5, 8.2, null, 1),
        ProfilePoint(300.0, 47.5, 8.3, null, 1),
    )
    private val result = AnalysisResult(
        stretches = listOf(ClassedStretch(0.0, 50.0, "sun"), ClassedStretch(50.0, 250.0, "shade"), ClassedStretch(250.0, 300.0, "sun")),
        legend = listOf(
            LegendEntry("sun", "Sun", DataColour.SUN, LinePattern.SOLID),
            LegendEntry("shade", "Terrain shade", DataColour.SHADE, LinePattern.DASHED),
        ),
        summary = emptyList(),
        accessibleSummary = "",
        inputs = emptyList(),
    )

    @Test
    fun bandFollowsTheStretches() {
        val band = bandOf(result, DataPalette.HighContrast)
        assertEquals(3, band.size)
        assertEquals(DataPalette.HighContrast.colour(DataClass.SUN), band[0].colour)
        assertEquals(DataPattern.DASHED, band[1].pattern)
        assertEquals(50.0 to 250.0, band[1].fromM to band[1].toM)
    }

    @Test
    fun theClassAtADistanceIsNamed() {
        assertEquals("Sun", classAt(result, 10.0))
        assertEquals("Terrain shade", classAt(result, 50.0))
        assertEquals("Sun", classAt(result, 300.0))
        assertNull(classAt(result, 400.0))
    }

    @Test
    fun defaultLinesAreSolidInTheCompanionAppsColours() {
        val lines = classedLines(points, result, DataPalette.Default)
        assertEquals(setOf(null), lines.map { it.dash }.toSet())
        val colours = setOf(DataPalette.Default.colour(DataClass.SUN), DataPalette.Default.colour(DataClass.SHADE))
        assertEquals(colours, lines.map { it.colour }.toSet())
        assertEquals(setOf(DataPattern.SOLID), bandOf(result, DataPalette.Default).map { it.pattern }.toSet())
    }

    @Test
    fun cloudTokensHaveTheirOwnClasses() {
        assertEquals(DataClass.PARTLY_SUN, DataColour.PARTLY_SUN.dataClass())
        assertEquals(DataClass.CLOUDED, DataColour.CLOUDED.dataClass())
    }

    @Test
    fun linesFollowTheStretches() {
        val lines = classedLines(points, result, DataPalette.HighContrast)
        assertEquals(2, lines.size, "one entry per class")
        val sun = lines.first { it.colour == DataPalette.HighContrast.colour(DataClass.SUN) }
        assertEquals(null, sun.dash)
        // 0–50 m: from the start to halfway to the second point; 250–300 m: in the second part.
        assertEquals(listOf(LatLon(47.0, 8.0), LatLon(47.0, 8.05)), sun.lines[0].map { it.round() })
        assertEquals(listOf(LatLon(47.5, 8.25), LatLon(47.5, 8.3)), sun.lines[1].map { it.round() })
        val shade = lines.first { it.colour == DataPalette.HighContrast.colour(DataClass.SHADE) }
        // 50–250 m crosses the gap between the parts: two lines, nothing drawn across the gap.
        assertEquals(
            listOf(listOf(LatLon(47.0, 8.05), LatLon(47.0, 8.1), LatLon(47.0, 8.2)), listOf(LatLon(47.5, 8.2), LatLon(47.5, 8.25))),
            shade.lines.map { line -> line.map { it.round() } },
        )
        assertEquals(listOf(1f, 2.5f), shade.dash, "dashes of 2 and gaps of 1.5 widths once the map's round caps are on")
    }

    private fun LatLon.round() = LatLon(Math.round(lat * 1e6) / 1e6, Math.round(lon * 1e6) / 1e6)
}
