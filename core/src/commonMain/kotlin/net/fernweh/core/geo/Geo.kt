package net.fernweh.core.geo

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A rectangle in degrees. */
data class LatLonBox(val minLat: Double, val minLon: Double, val maxLat: Double, val maxLon: Double)

object Geo {
    const val EARTH_RADIUS_M = 6_371_008.8
    private const val DEG = PI / 180

    /** Great-circle distance in metres (haversine). */
    fun distance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = (lat2 - lat1) * DEG
        val dLon = (lon2 - lon1) * DEG
        val a = sin(dLat / 2).let { it * it } + cos(lat1 * DEG) * cos(lat2 * DEG) * sin(dLon / 2).let { it * it }
        return 2 * EARTH_RADIUS_M * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}

/** A position in degrees (WGS 84). */
data class LatLon(val lat: Double, val lon: Double)
