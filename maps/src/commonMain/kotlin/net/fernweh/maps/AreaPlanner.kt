package net.fernweh.maps

import net.fernweh.core.geo.Geo
import net.fernweh.core.geo.LatLon
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max

/** What one tile set contributes to an area: its tiles at [zooms]. */
data class AreaLayer(val set: TileSet, val zooms: IntRange)

/**
 * What one tile set contributes to a trail's corridor: its tiles at [zooms] within [radiusMeters]
 * of the trail. Terrain plugins declare layers like this for what they analyse (step 6).
 */
data class CorridorLayer(val set: TileSet, val zooms: IntRange, val radiusMeters: Double)

/** Tiles and an approximate size, checked against the provider's limits. */
data class AreaEstimate(val tiles: Int, val approxBytes: Long, val openFreeMapTiles: Int, val openFreeMapBytes: Long) {
    /** OpenFreeMap allows offline downloads of at most 3,000 tiles and 50 MB each (docs/adr/0004). */
    val withinLimits: Boolean get() = openFreeMapTiles <= OFM_MAX_TILES && openFreeMapBytes <= OFM_MAX_BYTES

    companion object {
        const val OFM_MAX_TILES = 3_000
        const val OFM_MAX_BYTES = 45L * 1024 * 1024 // 50 MB with room for estimation error

        /** Estimates [keys] from the measured typical tile sizes of their sets. */
        fun of(keys: Collection<TileKey>): AreaEstimate {
            var bytes = 0L
            var ofmTiles = 0
            var ofmBytes = 0L
            for (key in keys) {
                val set = TileSets.byId(key.set) ?: continue
                val b = set.typicalBytes(key.z)
                bytes += b
                if (set.host == TileSets.OPENFREEMAP_HOST) {
                    ofmTiles++
                    ofmBytes += b
                }
            }
            return AreaEstimate(keys.size, bytes, ofmTiles, ofmBytes)
        }
    }
}

/**
 * A planned offline area: every tile it keeps, and what still has to be downloaded. Tiles another
 * area already stored are shared, so only [toFetch] counts against the provider's limits.
 */
data class AreaPlan(val bounds: Bounds, val tiles: Set<TileKey>, val toFetch: AreaEstimate) {
    val alreadyStored: Int get() = tiles.size - toFetch.tiles
}

/** Which tiles an area needs. Pure arithmetic, no storage or network. */
object AreaPlanner {
    private const val METERS_PER_DEGREE = 111_320.0
    private const val MIN_RADIUS_M = 100.0
    private const val MAX_LAT = 85.0
    private const val MAX_LON = 180.0
    private const val RADIANS_PER_DEGREE = PI / MAX_LON

    /** [region]'s estimate from tile counts alone, without listing the tiles (cheap for any size). */
    fun roughEstimate(bounds: Bounds, layers: List<AreaLayer>): AreaEstimate {
        var tiles = 0L
        var bytes = 0L
        var ofmTiles = 0L
        var ofmBytes = 0L
        for (layer in layers) for (z in layer.zooms) {
            val n = TileMath.count(bounds, z..z).toLong()
            val b = n * layer.set.typicalBytes(z)
            tiles += n
            bytes += b
            if (layer.set.host == TileSets.OPENFREEMAP_HOST) {
                ofmTiles += n
                ofmBytes += b
            }
        }
        return AreaEstimate(tiles.toIntSaturated(), bytes, ofmTiles.toIntSaturated(), ofmBytes)
    }

    private fun Long.toIntSaturated(): Int = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    /** Every tile of [layers] that touches [bounds]. */
    fun region(bounds: Bounds, layers: List<AreaLayer>): Set<TileKey> =
        layers.flatMapTo(LinkedHashSet()) { TileMath.tiles(it.set.id, bounds, it.zooms).asIterable() }

    /**
     * Every tile of [layers] within each layer's radius of [lines]. Each line is walked in steps of
     * half the radius, and the tiles under a square of the radius around each step are taken: a
     * slight over-approximation of the true buffer, which keeps it simple and never leaves gaps.
     * Lines are not joined, so the gap between two segments is not downloaded.
     */
    fun corridor(lines: List<List<LatLon>>, layers: List<CorridorLayer>): Set<TileKey> {
        val tiles = LinkedHashSet<TileKey>()
        for ((radius, group) in layers.groupBy { max(it.radiusMeters, MIN_RADIUS_M) }) {
            val boxes = lines.flatMap { sample(it, radius / 2) }.map { box(it, radius) }
            for (layer in group) tiles += tilesUnder(boxes, layer)
        }
        return tiles
    }

    private fun tilesUnder(boxes: List<Bounds>, layer: CorridorLayer): Sequence<TileKey> =
        layer.zooms.asSequence().flatMap { z -> boxes.asSequence().flatMap { TileMath.tiles(layer.set.id, it, z..z) } }

    /** The bounding box of [lines], for showing an area on the map. */
    fun bounds(lines: List<List<LatLon>>): Bounds {
        val all = lines.flatten()
        require(all.isNotEmpty()) { "No points" }
        return Bounds(all.minOf { it.lon }, all.minOf { it.lat }, all.maxOf { it.lon }, all.maxOf { it.lat })
    }

    /** Points along [line] at most [spacing] metres apart, including every vertex. */
    private fun sample(line: List<LatLon>, spacing: Double): List<LatLon> {
        if (line.size < 2) return line
        val out = mutableListOf(line.first())
        for ((a, b) in line.zipWithNext()) {
            val n = ceil(Geo.distance(a.lat, a.lon, b.lat, b.lon) / spacing).toInt()
            for (i in 1..n) out += LatLon(a.lat + (b.lat - a.lat) * i / n, a.lon + (b.lon - a.lon) * i / n)
        }
        return out
    }

    private fun box(p: LatLon, radius: Double): Bounds {
        val dLat = radius / METERS_PER_DEGREE
        val dLon = radius / (METERS_PER_DEGREE * cos(p.lat.coerceIn(-MAX_LAT, MAX_LAT) * RADIANS_PER_DEGREE))
        return Bounds(
            (p.lon - dLon).coerceAtLeast(-MAX_LON),
            (p.lat - dLat).coerceAtLeast(-MAX_LAT),
            (p.lon + dLon).coerceAtMost(MAX_LON),
            (p.lat + dLat).coerceAtMost(MAX_LAT),
        )
    }
}
