package net.fernweh.ui.offline

import androidx.compose.runtime.Composable
import net.fernweh.ui.Formats
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.coord_east
import net.fernweh.ui.resources.coord_north
import net.fernweh.ui.resources.coord_pair
import net.fernweh.ui.resources.coord_south
import net.fernweh.ui.resources.coord_west
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/** Templates for a latitude and longitude ("%1$s° N"…), and how numbers are written. */
data class CoordinateWords(
    val north: String,
    val south: String,
    val east: String,
    val west: String,
    /** Joins latitude and longitude; not a comma where numbers have decimal commas. */
    val pair: String,
    val number: (Double, Int) -> String,
)

/** A point in words, to two decimals (about 1 km): "46.55° N, 8.02° E". */
fun coordinates(lat: Double, lon: Double, words: CoordinateWords): String {
    val latText = (if (lat >= 0) words.north else words.south).replace("%1\$s", words.number(abs(lat), 2))
    val lonText = (if (lon >= 0) words.east else words.west).replace("%1\$s", words.number(abs(lon), 2))
    return pair(words.pair, latText, lonText)
}

@Composable
fun rememberCoordinateWords() = CoordinateWords(
    north = stringResource(Res.string.coord_north),
    south = stringResource(Res.string.coord_south),
    east = stringResource(Res.string.coord_east),
    west = stringResource(Res.string.coord_west),
    pair = stringResource(Res.string.coord_pair),
    number = Formats::decimal,
)

private fun pair(template: String, first: String, second: String) = template.replace("%1\$s", first).replace("%2\$s", second)
