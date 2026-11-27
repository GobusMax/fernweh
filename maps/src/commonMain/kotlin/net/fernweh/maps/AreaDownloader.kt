package net.fernweh.maps

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.fernweh.net.FetchResult
import net.fernweh.net.Gateway

/**
 * [done] counts tiles tried; [failed] counts tiles and resources (glyphs, sprites) that could not
 * be fetched. A tile the provider does not have is not a failure.
 */
data class DownloadProgress(val done: Int, val total: Int, val bytes: Long, val failed: Int)

/**
 * Downloads tiles into the [store], through the [gateway] (so the same host rules, offline
 * switch, User-Agent and parallel limit apply), plus the TileJSON, glyphs and sprites the map
 * needs to draw them offline.
 */
class AreaDownloader(private val gateway: Gateway, private val store: TileStore) {

    /**
     * Fetches [keys]. [templates] gives each tile set's URL template; a set without one (its
     * TileJSON unreachable) counts as failed. Tiles the provider does not have are stored empty.
     */
    suspend fun fetch(
        keys: List<TileKey>,
        templates: Map<String, String?>,
        resources: List<String>,
        onProgress: (DownloadProgress) -> Unit,
    ): DownloadProgress {
        val resourceFailures = keepResources(resources)
        val (jobs, unreachable) = keys.partition { templates[it.set] != null }
        val lock = Mutex()
        var progress = DownloadProgress(unreachable.size, keys.size, 0, unreachable.size + resourceFailures)
        onProgress(progress)
        val queue = Channel<TileKey>(Channel.UNLIMITED)
        jobs.forEach { queue.trySend(it) }
        queue.close()
        val batch = mutableListOf<Pair<TileKey, ByteArray>>()
        // Stopped or not, tiles already fetched are kept: Resume must not ask for them again.
        try {
            fetchAll(queue, templates, lock, batch) { update -> progress = update(progress).also(onProgress) }
        } finally {
            if (batch.isNotEmpty()) withContext(NonCancellable) { store.putTiles(batch) }
        }
        return progress
    }

    /** Runs the workers over [queue]; [report] updates the progress under [lock]. */
    private suspend fun fetchAll(
        queue: Channel<TileKey>,
        templates: Map<String, String?>,
        lock: Mutex,
        batch: MutableList<Pair<TileKey, ByteArray>>,
        report: ((DownloadProgress) -> DownloadProgress) -> Unit,
    ) {
        coroutineScope {
            repeat(WORKERS) {
                launch {
                    for (key in queue) {
                        val bytes = tileBytes(gateway.get(templates.getValue(key.set)!!.fillTemplate(key)))
                        val toStore = lock.withLock {
                            if (bytes != null) batch += key to bytes
                            report { p ->
                                p.copy(
                                    done = p.done + 1,
                                    bytes = p.bytes + (bytes?.size ?: 0),
                                    failed = p.failed + if (bytes == null) 1 else 0,
                                )
                            }
                            if (batch.size >= BATCH) batch.toList().also { batch.clear() } else null
                        }
                        toStore?.let { withContext(NonCancellable) { store.putTiles(it) } }
                    }
                }
            }
        }
    }

    /** Fetches the styles, glyphs and sprites not stored yet; returns how many could not be fetched. */
    private suspend fun keepResources(urls: List<String>): Int = urls.count { url ->
        if (store.resource(url) != null) return@count false
        val ok = gateway.get(url) as? FetchResult.Ok
        ok?.let { store.putResource(url, it.bytes, it.etag) }
        ok == null
    }

    /** What to store for a tile: its bytes, empty if the provider has none, null if it failed. */
    private fun tileBytes(result: FetchResult): ByteArray? = when (result) {
        is FetchResult.Ok -> result.bytes
        FetchResult.NotFound -> EMPTY
        else -> null
    }

    private companion object {
        /** OpenFreeMap's limit for offline downloads (docs/adr/0004). The gateway enforces it per host too. */
        const val WORKERS = 4
        const val BATCH = 50
        val EMPTY = ByteArray(0)
    }
}
