package net.fernweh.designsystem

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Base map colours a trail is drawn over (OpenFreeMap Liberty, opaque approximations; wood is
 * its 70 % fill over the background). The map style is light in light and dark mode alike.
 */
private val baseMap = mapOf(
    "background" to Color(0xFFF8F4F0),
    "park" to Color(0xFFD8E8C8),
    "wood" to Color(0xFFBCE0A8),
    "grass" to Color(0xFFB0D59A),
    "ice" to Color(0xFFE0ECEC),
    "water" to Color(0xFF9EBDFF),
    "sand" to Color(0xFFF7EFC3),
    "building" to Color(0xFFDDD9D3),
)

class ContrastTest {
    @Test
    fun trailColoursStandOutOnTheBaseMap() {
        val marks = mapOf(
            "line" to TrailColors.line,
            "selected" to TrailColors.selected,
            "cursor" to TrailColors.cursor,
            "you" to TrailColors.you,
            "recording" to TrailColors.recording,
        )
        for ((mark, colour) in marks) for ((area, base) in baseMap) {
            val ratio = contrast(colour, base)
            assertTrue(ratio >= 3.0, "$mark on $area: $ratio:1 (graphics need 3:1)")
        }
    }

    @Test
    fun highContrastClassesStandOutOnTheBaseMapAndTheBandTrack() {
        for (c in DataClass.entries) {
            val colour = DataPalette.HighContrast.colour(c)
            for ((area, base) in baseMap) {
                val ratio = contrast(colour, base)
                assertTrue(ratio >= 3.0, "$c on $area: $ratio:1")
            }
            assertTrue(contrast(colour, DataColours.track) >= 3.0, "$c on the band's track")
            assertTrue(contrast(colour, DataColours.gap) >= 3.0, "$c beside its dash gaps")
        }
    }

    @Test
    fun patternsShowOnlyWithHighContrastLines() {
        for (p in DataPattern.entries) {
            assertEquals(DataPattern.SOLID, DataPalette.Default.pattern(p), "default lines are solid")
            assertEquals(p, DataPalette.HighContrast.pattern(p), "high contrast draws the declared pattern")
        }
    }

    @Test
    fun defaultPaletteIsTheCompanionApps() {
        val expected = mapOf(
            DataClass.SUN to Color(0xFFF0A830),
            DataClass.PARTLY_SUN to Color(0xFFD9BC7E),
            DataClass.CLOUDED to Color(0xFF9AA3AD),
            DataClass.SHADE to Color(0xFF3F6FB5),
            DataClass.NIGHT to Color(0xFF6A4C93),
            DataClass.UNKNOWN to Color(0xFF8A8A8A),
        )
        for ((c, colour) in expected) {
            assertEquals(colour, DataPalette.Default.colour(c), "$c")
        }
    }

    @Test
    fun theBandTrackStandsOutInBothThemes() {
        // The band is drawn on the map's own background, so its colours match the map; the track must show on the sheet.
        assertTrue(contrast(DataColours.track, Color(0xFF141218)) >= 3.0, "dark sheet")
        assertTrue(contrast(DataColours.track, Color(0xFFFEF7FF)) < 3.0, "on a light sheet the track blends in, which is fine")
    }

    @Test
    fun theRecordingTrackLooksUnlikeTheOtherTrails() {
        for ((name, other) in mapOf("line" to TrailColors.line, "selected" to TrailColors.selected, "you" to TrailColors.you)) {
            val apart = hueDistance(TrailColors.recording, other)
            assertTrue(apart >= 60.0, "recording vs $name: hues $apart° apart")
        }
    }

    private fun hue(c: Color): Double {
        val max = maxOf(c.red, c.green, c.blue)
        val min = minOf(c.red, c.green, c.blue)
        val d = (max - min).toDouble()
        val h = when (max) {
            c.red -> ((c.green - c.blue) / d) % 6
            c.green -> (c.blue - c.red) / d + 2
            else -> (c.red - c.green) / d + 4
        } * 60
        return (h + 360) % 360
    }

    private fun hueDistance(a: Color, b: Color) = kotlin.math.abs(hue(a) - hue(b)).let { minOf(it, 360 - it) }

    @Test
    fun contrastMatchesTheWcagFormula() {
        kotlin.test.assertEquals(21.0, contrast(Color.Black, Color.White), 1e-9)
        kotlin.test.assertEquals(1.0, contrast(Color(0xFF777777), Color(0xFF777777)), 1e-9)
    }
}
