package net.fernweh.ui

import net.fernweh.ui.map.freedSize
import net.fernweh.ui.map.SheetRestore
import net.fernweh.ui.map.sheetForTapOnTrail
import net.fernweh.core.pace.PacePreset
import net.fernweh.core.pace.TimeEstimate
import net.fernweh.core.track.Profile
import net.fernweh.data.Origin
import net.fernweh.data.TrailDetails
import net.fernweh.data.TrailSummary
import net.fernweh.ui.map.KeyNumber
import net.fernweh.ui.map.TrailView
import net.fernweh.ui.map.TrailWords
import net.fernweh.ui.map.describeProfilePoint
import net.fernweh.ui.map.duration
import net.fernweh.ui.map.keyNumbers
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

private const val NB = " "

private val words = TrailWords(
    unnamed = "Unnamed track",
    km = "%1\$s${NB}km",
    up = "↑$NB%1\$s${NB}m",
    down = "↓$NB%1\$s${NB}m",
    hoursMinutes = "%1\$s${NB}h${NB}%2\$s${NB}min",
    height = "%1\$s${NB}m",
    minutes = "%1\$s${NB}min",
    distanceLabel = "Distance",
    ascentLabel = "Ascent",
    descentLabel = "Descent",
    number = { v, d -> String.format(Locale.ROOT, "%.${d}f", v) },
)

private fun view(ascent: Double?, descent: Double?) = TrailView(
    details = TrailDetails(
        summary = TrailSummary("t", "Ridge", Origin.IMPORT, 0, null, 4400.0, ascent, descent, null),
        description = null,
        lines = emptyList(),
        profile = Profile(emptyList()),
        waypoints = emptyList(),
    ),
    sections = emptyList(),
    estimate = TimeEstimate(16_800.0, ascent != null, PacePreset.SIGNPOSTS.pace),
    offline = null,
)

class TrailTextTest {
    @Test
    fun keyNumbersAreDistanceAndClimbsWithSpokenLabels() {
        assertEquals(
            listOf(
                KeyNumber("4.4${NB}km", "Distance, 4.4${NB}km"),
                KeyNumber("↑${NB}740${NB}m", "Ascent, 740${NB}m"),
                KeyNumber("↓${NB}700${NB}m", "Descent, 700${NB}m"),
            ),
            keyNumbers(view(740.0, descent = 700.0), words),
        )
    }

    @Test
    fun keyNumbersWithoutElevationAreJustTheDistance() {
        assertEquals(listOf(KeyNumber("4.4${NB}km", "Distance, 4.4${NB}km")), keyNumbers(view(null, descent = null), words))
    }

    @Test
    fun durationIsRoundedToFiveMinutes() {
        assertEquals("4${NB}h${NB}40${NB}min", words.duration(16_800.0))
        assertEquals("35${NB}min", words.duration(2_000.0))
    }

    @Test
    fun profileDescriptionSkipsMissingParts() {
        assertEquals("1.2${NB}km, 1420${NB}m, climbing", describeProfilePoint(words, 1200.0, 1420.0, "climbing"))
        assertEquals("1.2${NB}km, climbing", describeProfilePoint(words, 1200.0, null, "climbing"))
        assertEquals("1.2${NB}km, 1420${NB}m", describeProfilePoint(words, 1200.0, 1420.0, null))
    }

    @Test
    fun messagesWithAnActionWaitForTheUser() {
        assertEquals(androidx.compose.material3.SnackbarDuration.Indefinite, timingFor(action = "Turn off"))
        assertEquals(androidx.compose.material3.SnackbarDuration.Long, timingFor(action = null))
    }

    @Test
    fun deleteMentionsOnlyASizeThatIsFreed() {
        assertEquals(6_100_000L, freedSize(6_100_000L))
        assertEquals(null, freedSize(0L), "tiles shared with another area free nothing")
        assertEquals(null, freedSize(null))
    }

    @Test
    fun aSavedSheetHeightOnlyReturnsWithItsTrail() {
        val restore = SheetRestore(trailId = "a", height = net.fernweh.designsystem.SheetHeight.FULL)
        assertEquals(net.fernweh.designsystem.SheetHeight.FULL, restore.forTrail("a"))
        assertEquals(null, restore.forTrail("b"), "a trail chosen after the remembered one is gone opens as new")
    }

    @Test
    fun aTapOnTheSelectedTrailOpensItsSheetFromTheHandle() {
        val h = net.fernweh.designsystem.SheetHeight.entries
        assertEquals(net.fernweh.designsystem.SheetHeight.HALF, sheetForTapOnTrail(net.fernweh.designsystem.SheetHeight.HANDLE))
        for (other in h - net.fernweh.designsystem.SheetHeight.HANDLE) {
            assertEquals(null, sheetForTapOnTrail(other), "at $other the sheet stays where it is")
        }
    }
}
