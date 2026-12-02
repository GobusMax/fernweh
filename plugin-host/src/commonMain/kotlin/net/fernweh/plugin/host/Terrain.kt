package net.fernweh.plugin.host

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import net.fernweh.core.geo.Geo
import net.fernweh.plugin.api.ElevationGrid
import net.fernweh.plugin.api.SnapshotPoint
import net.fernweh.plugin.api.TerrainNeed
import net.fernweh.plugin.api.TerrainResult
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

/** A terrain tile's address (XYZ, y from the north). */
data class TerrainKey(val z: Int, val x: Int, val y: Int)

/** An image as ARGB pixels, row by row from the top left. */
class DecodedImage(val width: Int, val height: Int, val argb: IntArray)

/** Decodes a PNG or WebP image; null if it can't be read. */
expect fun decodeImage(bytes: ByteArray): DecodedImage?

/** Mapzen/Tilezen "Terrarium" heights: R·256 + G + B/256 − 32768 metres. */
object Terrarium {
    @Suppress("MagicNumber") // the encoding's constants
    fun heights(argb: IntArray): FloatArray = FloatArray(argb.size) { i ->
        val p = argb[i]
        ((p shr 16) and 0xFF) * 256f + ((p shr 8) and 0xFF) + (p and 0xFF) / 256f - 32768f
    }
}

/**
 * The tiles a plugin's terrain needs cover around a trail. The same rule as Ridge Light's
 * `TilePlanner` (a test checks they agree): probe points at most a quarter of the radius (and
 * 500 m) apart, each with the tiles within the radius plus two pixels.
 */
object TerrainPlanner {
    private const val EARTH_RADIUS_M = Geo.EARTH_RADIUS_M
    private const val DEG = PI / 180
    private const val MAX_LAT = 85.05112878
    private const val PROBE_SPACING_M = 500.0
    private const val PADDING_PX = 2

    fun tiles(needs: List<TerrainNeed>, points: List<SnapshotPoint>): Set<TerrainKey> {
        val out = LinkedHashSet<TerrainKey>()
        for (need in needs) {
            @Suppress("MagicNumber")
            val spacing = min(need.radiusM / 4, PROBE_SPACING_M)
            var last: SnapshotPoint? = null
            for ((i, p) in points.withIndex()) {
                val isLast = i == points.size - 1
                if (last != null && !isLast && Geo.distance(last.lat, last.lon, p.lat, p.lon) < spacing) continue
                addAround(p, need, out)
                last = p
            }
        }
        return out
    }

    @Suppress("MagicNumber")
    private fun addAround(p: SnapshotPoint, need: TerrainNeed, out: MutableSet<TerrainKey>) {
        val z = need.zoom
        val n = 1 shl z
        val r = need.radiusM + PADDING_PX * 2 * PI * EARTH_RADIUS_M * cos(p.lat * DEG) / (n.toDouble() * need.tileSize)
        val dLat = r / EARTH_RADIUS_M / DEG
        val north = min(85.0, p.lat + dLat)
        val south = max(-85.0, p.lat - dLat)
        val dLon = r / (EARTH_RADIUS_M * cos(max(abs(north), abs(south)) * DEG)) / DEG
        val x0 = floor((p.lon - dLon + 180.0) / 360.0 * n).toInt()
        val x1 = floor((p.lon + dLon + 180.0) / 360.0 * n).toInt()
        val y0 = floor(mercatorY(north) * n).toInt().coerceAtLeast(0)
        val y1 = floor(mercatorY(south) * n).toInt().coerceAtMost(n - 1)
        for (y in y0..y1) for (x in x0..x1) out += TerrainKey(z, ((x % n) + n) % n, y)
    }

    @Suppress("MagicNumber")
    private fun mercatorY(lat: Double): Double {
        val phi = lat.coerceIn(-MAX_LAT, MAX_LAT) * DEG
        return (1.0 - ln(tan(phi) + 1.0 / cos(phi)) / PI) / 2.0
    }
}

sealed interface TileDownload {
    class Ok(val bytes: ByteArray) : TileDownload

    /** The provider has no tile here (nothing to analyse there; not a gap). */
    data object NotThere : TileDownload

    /** "Work offline" is on, or there is no connection. */
    data object Offline : TileDownload

    data object Failed : TileDownload
}

/** Where terrain tiles come from: the offline tile store, then a download through the gateway. */
interface TerrainTiles {
    /** The stored tile (offline areas); empty bytes mean the provider has none there; null if not stored. */
    suspend fun stored(key: TerrainKey): ByteArray?

    suspend fun download(key: TerrainKey): TileDownload
}

/**
 * Elevation grids for plugins (docs/adr/0010-plugin-host.md): plans the tiles, takes stored ones,
 * downloads the rest (at most [parallel] at a time) unless offline, and decodes them. Downloads are
 * kept in memory for the session (up to [maxCacheBytes]); "Make available offline" keeps them for good.
 */
class TerrainService(
    private val tiles: TerrainTiles,
    private val decode: (ByteArray) -> DecodedImage? = ::decodeImage,
    private val maxCacheBytes: Long = DEFAULT_CACHE_BYTES,
    private val parallel: Int = DEFAULT_PARALLEL,
    private val maxTiles: Int = DEFAULT_MAX_TILES,
) {
    private val cache = LinkedHashMap<TerrainKey, ByteArray>()
    private var cacheBytes = 0L
    private val cacheLock = Mutex()

    private sealed interface Loaded {
        class Grid(val grid: ElevationGrid) : Loaded

        data object Nothing : Loaded

        class Missing(val offline: Boolean) : Loaded
    }

    suspend fun grids(needs: List<TerrainNeed>, around: List<SnapshotPoint>, onProgress: (Int, Int) -> Unit): TerrainResult {
        val keys = TerrainPlanner.tiles(needs, around).toList()
        if (keys.size > maxTiles) return TerrainResult(emptyList(), keys.size)
        val permits = Semaphore(parallel)
        val progress = Mutex()
        var done = 0
        onProgress(0, keys.size)
        val loaded = coroutineScope {
            keys.map { key ->
                async {
                    permits.withPermit { load(key) }.also {
                        progress.withLock { onProgress(++done, keys.size) }
                    }
                }
            }.awaitAll()
        }
        val missing = loaded.filterIsInstance<Loaded.Missing>()
        return TerrainResult(
            grids = loaded.filterIsInstance<Loaded.Grid>().map { it.grid },
            missing = missing.size,
            offline = missing.any { it.offline },
        )
    }

    private suspend fun load(key: TerrainKey): Loaded = when (val source = bytesOf(key)) {
        // Unreadable bytes (a captive portal's page, a cut-off download) aren't kept: Try again fetches the tile anew.
        is TileDownload.Ok -> decodeGrid(key, source.bytes).also { if (it is Loaded.Missing) forget(key) }
        TileDownload.NotThere -> Loaded.Nothing
        TileDownload.Offline -> Loaded.Missing(offline = true)
        TileDownload.Failed -> Loaded.Missing(offline = false)
    }

    /** Stored, else cached, else downloaded (and cached). */
    private suspend fun bytesOf(key: TerrainKey): TileDownload {
        val known = tiles.stored(key) ?: cached(key)
        if (known != null) return TileDownload.Ok(known)
        return tiles.download(key).also { if (it is TileDownload.Ok) remember(key, it.bytes) }
    }

    private fun decodeGrid(key: TerrainKey, bytes: ByteArray): Loaded {
        if (bytes.isEmpty()) return Loaded.Nothing
        val image = decode(bytes)?.takeIf { it.width == it.height && it.width > 1 } ?: return Loaded.Missing(offline = false)
        return Loaded.Grid(ElevationGrid(key.z, key.x, key.y, image.width, Terrarium.heights(image.argb)))
    }

    private suspend fun cached(key: TerrainKey): ByteArray? = cacheLock.withLock {
        cache.remove(key)?.also { cache[key] = it } // most recently used last
    }

    private suspend fun forget(key: TerrainKey) = cacheLock.withLock {
        cache.remove(key)?.let { cacheBytes -= it.size }
    }

    private suspend fun remember(key: TerrainKey, bytes: ByteArray) = cacheLock.withLock {
        cache.remove(key)?.let { cacheBytes -= it.size }
        cache[key] = bytes
        cacheBytes += bytes.size
        while (cacheBytes > maxCacheBytes && cache.isNotEmpty()) {
            val oldest = cache.keys.first()
            cacheBytes -= cache.remove(oldest)!!.size
        }
    }

    companion object {
        const val DEFAULT_CACHE_BYTES = 32L * 1024 * 1024
        const val DEFAULT_PARALLEL = 4

        /** More than this is not a trail's surroundings (a 13 km trail needs about 40). */
        const val DEFAULT_MAX_TILES = 400
    }
}
