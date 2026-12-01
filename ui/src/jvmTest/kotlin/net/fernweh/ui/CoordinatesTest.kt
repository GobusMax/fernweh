package net.fernweh.ui

import net.fernweh.ui.offline.CoordinateWords
import net.fernweh.ui.offline.coordinates
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

private const val NB = " "

private val en = CoordinateWords(
    north = "%1\$s°${NB}N",
    south = "%1\$s°${NB}S",
    east = "%1\$s°${NB}E",
    west = "%1\$s°${NB}W",
    pair = "%1\$s, %2\$s",
    number = { v, d -> String.format(Locale.ROOT, "%.${d}f", v) },
)

private val de = CoordinateWords(
    north = "%1\$s°${NB}N",
    south = "%1\$s°${NB}S",
    east = "%1\$s°${NB}O",
    west = "%1\$s°${NB}W",
    pair = "%1\$s / %2\$s",
    number = { v, d -> String.format(Locale.GERMAN, "%.${d}f", v) },
)

class CoordinatesTest {
    @Test
    fun anUnnamedAreaIsToldApartByItsCentre() {
        assertEquals("46.55°${NB}N, 8.02°${NB}E", coordinates(46.5512, 8.0249, en))
        assertEquals("33.87°${NB}S, 151.21°${NB}E", coordinates(-33.8688, 151.2093, en))
        assertEquals("40.71°${NB}N, 74.01°${NB}W", coordinates(40.7128, -74.006, en))
    }

    @Test
    fun germanDecimalCommasDontClashWithTheSeparator() {
        assertEquals("46,55°${NB}N / 8,02°${NB}O", coordinates(46.5512, 8.0249, de))
    }
}
