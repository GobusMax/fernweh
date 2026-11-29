package net.fernweh.ui

import net.fernweh.core.pace.PacePreset
import net.fernweh.core.pace.TimeEstimate
import net.fernweh.core.track.Profile
import net.fernweh.core.track.Section
import net.fernweh.core.track.SectionKind
import net.fernweh.data.Origin
import net.fernweh.data.TrailDetails
import net.fernweh.data.TrailSummary
import net.fernweh.ui.map.TrailView
import net.fernweh.ui.map.TrailWords
import net.fernweh.ui.map.describeProfilePoint
import net.fernweh.ui.map.sectionLine
import net.fernweh.ui.map.summaryParagraph
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

private const val NB = " "

private val words = TrailWords(
    unnamed = "Unnamed track",
    climb = "Climb",
    descent = "Descent",
    flat = "Flat",
    km = "%1\$s${NB}km",
    up = "↑$NB%1\$s${NB}m",
    down = "↓$NB%1\$s${NB}m",
    grade = "%1\$s$NB%",
    hoursMinutes = "%1\$s${NB}h %2\$s${NB}min",
    height = "%1\$s${NB}m",
    minutes = "%1\$s${NB}min",
    summary = "%1\$s. %2\$s, %3\$s, %4\$s. About %5\$s walking at the “%6\$s” pace.",
    summaryFlat = "%1\$s. %2\$s. About %3\$s walking at the “%4\$s” pace; no elevation data, so climbs are not counted.",
    paceName = { if (it == PacePreset.SIGNPOSTS) "Hiking signs" else it.name },
    number = { v, d -> String.format(Locale.ROOT, "%.${d}f", v) },
)

private fun view(ascent: Double?, usesElevation: Boolean) = TrailView(
    details = TrailDetails(
        summary = TrailSummary("t", "Ridge", Origin.IMPORT, 0, null, 4400.0, ascent, ascent, null),
        description = null,
        lines = emptyList(),
        profile = Profile(emptyList()),
        waypoints = emptyList(),
    ),
    sections = emptyList(),
    estimate = TimeEstimate(16_800.0, usesElevation, PacePreset.SIGNPOSTS),
    offline = null,
)

class TrailTextTest {
    @Test
    fun summaryParagraphNamesDistanceAscentAndTime() {
        assertEquals(
            "Ridge. 4.4${NB}km, ↑${NB}740${NB}m, ↓${NB}740${NB}m. About 4${NB}h 40${NB}min walking at the “Hiking signs” pace.",
            summaryParagraph(view(740.0, usesElevation = true), words),
        )
    }

    @Test
    fun summaryWithoutElevationSaysDistanceOnly() {
        assertEquals(
            "Ridge. 4.4${NB}km. About 4${NB}h 40${NB}min walking at the “Hiking signs” pace; no elevation data, so climbs are not counted.",
            summaryParagraph(view(null, usesElevation = false), words),
        )
    }

    @Test
    fun sectionLineHasKindLengthHeightAndGrade() {
        val climb = Section(SectionKind.CLIMB, 0.0, 1200.0, 500.0, 640.0, ascentM = 140.0, descentM = 0.0)
        assertEquals("Climb, 1.2${NB}km, ↑${NB}140${NB}m, 12$NB%", sectionLine(climb, words))
        val flat = Section(SectionKind.FLAT, 1200.0, 2000.0, 640.0, 642.0, ascentM = 2.0, descentM = 0.0)
        assertEquals("Flat, 0.8${NB}km", sectionLine(flat, words))
    }

    @Test
    fun profileDescriptionSkipsMissingParts() {
        assertEquals("1.2${NB}km, 1420${NB}m, climbing", describeProfilePoint(words, 1200.0, 1420.0, "climbing"))
        assertEquals("1.2${NB}km, climbing", describeProfilePoint(words, 1200.0, null, "climbing"))
        assertEquals("1.2${NB}km, 1420${NB}m", describeProfilePoint(words, 1200.0, 1420.0, null))
    }
}
