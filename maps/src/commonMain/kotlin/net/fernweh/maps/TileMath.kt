package net.fernweh.maps

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sinh
import kotlin.math.tan

/** A rectangle on the map, in degrees. */
data class Bounds(val west: Double, val south: Double, val east: Double, val north: Double) {
    init {
        require(east >= west && north >= south) { "Empty bounds $this" }
    }
}

/** Where the map looks. */
data class MapView(val lat: Double, val lon: Double, val zoom: Double)

/** Web-Mercator tile arithmetic (XYZ scheme). */
object TileMath {
    private const val MAX_LAT = 85.0511287798

    fun x(lon: Double, z: Int): Int = floor((lon + 180.0) / 360.0 * (1 shl z)).toInt().coerceIn(0, (1 shl z) - 1)

    fun y(lat: Double, z: Int): Int {
        val r = lat.coerceIn(-MAX_LAT, MAX_LAT) * PI / 180.0
        val v = (1.0 - ln(tan(r) + 1.0 / kotlin.math.cos(r)) / PI) / 2.0
        return floor(v * (1 shl z)).toInt().coerceIn(0, (1 shl z) - 1)
    }

    /** Longitude of the west edge of tile column [x]. */
    fun lon(x: Int, z: Int): Double = x.toDouble() / (1 shl z) * 360.0 - 180.0

    /** Latitude of the north edge of tile row [y]. */
    fun lat(y: Int, z: Int): Double = atan(sinh(PI * (1 - 2.0 * y / (1 shl z)))) * 180.0 / PI

    /** The rectangle covered by the tiles [xs] × [ys] at zoom [z]. */
    fun bounds(z: Int, xs: IntRange, ys: IntRange): Bounds =
        Bounds(lon(xs.first, z), lat(ys.last + 1, z), lon(xs.last + 1, z), lat(ys.first, z))

    fun count(bounds: Bounds, zooms: IntRange): Int = zooms.sumOf { z ->
        (x(bounds.east, z) - x(bounds.west, z) + 1) * (y(bounds.south, z) - y(bounds.north, z) + 1)
    }

    fun tiles(set: String, bounds: Bounds, zooms: IntRange): Sequence<TileKey> = sequence {
        for (z in zooms) for (x in x(bounds.west, z)..x(bounds.east, z)) for (y in y(bounds.north, z)..y(bounds.south, z)) {
            yield(TileKey(set, z, x, y))
        }
    }
}
