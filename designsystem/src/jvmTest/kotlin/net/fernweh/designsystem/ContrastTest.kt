package net.fernweh.designsystem

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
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
        )
        for ((mark, colour) in marks) for ((area, base) in baseMap) {
            val ratio = contrast(colour, base)
            assertTrue(ratio >= 3.0, "$mark on $area: $ratio:1 (graphics need 3:1)")
        }
    }

    @Test
    fun contrastMatchesTheWcagFormula() {
        kotlin.test.assertEquals(21.0, contrast(Color.Black, Color.White), 1e-9)
        kotlin.test.assertEquals(1.0, contrast(Color(0xFF777777), Color(0xFF777777)), 1e-9)
    }
}
