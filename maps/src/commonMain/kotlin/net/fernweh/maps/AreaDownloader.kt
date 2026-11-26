package net.fernweh.maps

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.fernweh.net.FetchResult
import net.fernweh.net.Gateway

/** What one tile set contributes to an area download. */
data class AreaLayer(val set: TileSet, val zooms: IntRange, val template: String? = null)

/** Tiles and an approximate size before downloading, checked against the provider's limits. */
data class AreaEstimate(val tiles: Int, val approxBytes: Long, val openFreeMapTiles: Int, val openFreeMapBytes: Long) {
    /** OpenFreeMap allows offline downloads of at most 3,000 tiles and 50 MB each (docs/adr/0004). */
    val withinLimits: Boolean get() = openFreeMapTiles <= OFM_MAX_TILES && openFreeMapBytes <= OFM_MAX_BYTES

    companion object {
        const val OFM_MAX_TILES = 3_000
        const val OFM_MAX_BYTES = 45L * 1024 * 1024 // 50 MB with room for estimation error
    }
}

data class DownloadProgress(val done: Int, val total: Int, val bytes: Long, val failed: Int)

/**
 * Downloads the tiles of an area into the [store], through the [gateway] (so the same host rules,
 * offline switch, User-Agent and parallel limit apply), plus the TileJSON, glyphs and sprites the
 * map needs to draw them offline.
 */
class AreaDownloader(private val gateway: Gateway, private val store: TileStore) {

    fun estimate(bounds: Bounds, layers: List<AreaLayer>): AreaEstimate {
        var tiles = 0
        var bytes = 0L
        var ofmTiles = 0
        var ofmBytes = 0L
        for (layer in layers) for (z in layer.zooms) {
            val n = TileMath.count(bounds, z..z)
            val b = n * layer.set.typicalBytes(z)
            tiles += n
            bytes += b
            if (layer.set.host == TileSets.OPENFREEMAP_HOST) {
                ofmTiles += n
                ofmBytes += b
            }
        }
        return AreaEstimate(tiles, bytes, ofmTiles, ofmBytes)
    }

    suspend fun download(
        bounds: Bounds,
        layers: List<AreaLayer>,
        resources: List<String>,
        onProgress: (DownloadProgress) -> Unit,
    ): DownloadProgress {
        for (url in resources) {
            if (store.resource(url) == null) {
                (gateway.get(url) as? FetchResult.Ok)?.let { store.putResource(url, it.bytes, it.etag) }
            }
        }
        // A layer whose URL template could not be resolved (its TileJSON unreachable) counts as failed.
        val (resolvable, unresolvable) = layers.partition { it.template != null }
        val unreachable = unresolvable.sumOf { store.missing(TileMath.tiles(it.set.id, bounds, it.zooms).toList()).size }
        val jobs = resolvable.flatMap { layer ->
            store.missing(TileMath.tiles(layer.set.id, bounds, layer.zooms).toList()).map { it to layer.template!! }
        }
        val lock = Mutex()
        var progress = DownloadProgress(unreachable, jobs.size + unreachable, 0, unreachable)
        onProgress(progress)
        val queue = Channel<Pair<TileKey, String>>(Channel.UNLIMITED)
        jobs.forEach { queue.trySend(it) }
        queue.close()
        val batch = mutableListOf<Pair<TileKey, ByteArray>>()
        coroutineScope {
            repeat(WORKERS) {
                launch {
                    for ((key, template) in queue) {
                        val result = gateway.get(template.fillTemplate(key))
                        val toStore = lock.withLock {
                            val ok = result as? FetchResult.Ok
                            if (ok != null) batch += key to ok.bytes
                            progress = progress.copy(
                                done = progress.done + 1,
                                bytes = progress.bytes + (ok?.bytes?.size ?: 0),
                                failed = progress.failed + if (ok == null && result != FetchResult.NotFound) 1 else 0,
                            )
                            onProgress(progress)
                            if (batch.size >= BATCH) batch.toList().also { batch.clear() } else null
                        }
                        toStore?.let { store.putTiles(it) }
                    }
                }
            }
        }
        if (batch.isNotEmpty()) store.putTiles(batch)
        return progress
    }

    private companion object {
        const val WORKERS = 4
        const val BATCH = 50
    }
}
