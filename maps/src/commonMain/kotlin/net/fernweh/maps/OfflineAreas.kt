package net.fernweh.maps

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.fernweh.core.geo.LatLon

sealed interface AreaStatus {
    data object Complete : AreaStatus

    /** Stopped, failed partly, or interrupted (the app was closed): [missingTiles] are not stored yet. */
    data class Incomplete(val missingTiles: Int) : AreaStatus

    /** Waiting for the download before it to finish. */
    data object Queued : AreaStatus

    data class Downloading(val progress: DownloadProgress) : AreaStatus
}

data class OfflineArea(val record: AreaRecord, val usage: AreaUsage, val status: AreaStatus) {
    val id: Long get() = record.id
}

/** All offline areas and what the map store uses in total (areas plus shared styles, glyphs and sprites). */
data class OfflineSummary(val areas: List<OfflineArea>, val storedBytes: Long)

/**
 * The user's offline areas (docs/adr/0007-offline-areas.md): planning against the provider's
 * limits, downloading one area at a time in the app's [scope], stopping, resuming and deleting.
 * Downloads are only ever started by the user; an interrupted one waits for "Resume".
 */
class OfflineAreas(
    private val store: TileStore,
    private val source: OfflineSource,
    private val downloader: AreaDownloader,
    private val scope: CoroutineScope,
    private val log: (String) -> Unit = {},
) {
    private val records = MutableStateFlow<Pair<List<Pair<AreaRecord, AreaUsage>>, Long>?>(null)

    /** Areas waiting or downloading; everything else takes its status from the store. */
    private val live = MutableStateFlow<Map<Long, AreaStatus>>(emptyMap())
    private val queue = Channel<Long>(Channel.UNLIMITED)
    private val running = MutableStateFlow<Pair<Long, Job>?>(null)

    /** Null until the store has been read once. */
    val summary: StateFlow<OfflineSummary?> = combine(records, live) { stored, liveStatus ->
        stored?.let { (list, bytes) ->
            OfflineSummary(list.map { (record, usage) -> OfflineArea(record, usage, liveStatus[record.id] ?: record.status(usage)) }, bytes)
        }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    private val _finished = Channel<OfflineArea>(Channel.BUFFERED)

    /**
     * Areas whose download just ended (completely or not), for a one-time notice. Kept until
     * collected, so a notice is not lost while no screen shows it.
     */
    val finished: Flow<OfflineArea> = _finished.receiveAsFlow()

    /** Refreshes write [records] in the order they read the store, so an older read never wins. */
    private val refreshing = Mutex()

    init {
        scope.launch {
            refresh()
            for (id in queue) {
                val job = scope.launch(start = CoroutineStart.LAZY) {
                    // A failure (storage full, say) leaves the area incomplete for "Resume"; it must not end the queue.
                    runCatching { download(id) }.onFailure { if (it !is CancellationException) log("Offline area $id: $it") }
                }
                running.value = id to job // from here on, "Stop" cancels the job itself
                if (!claim(id)) { // stopped while waiting
                    running.value = null
                    continue
                }
                job.start()
                job.join()
                running.value = null
                live.update { it - id }
                refresh()
                // Stopped by the user: no notice, they know.
                if (!job.isCancelled) records.value?.first?.firstOrNull { it.first.id == id }?.let { (record, usage) ->
                    _finished.trySend(OfflineArea(record, usage, record.status(usage)))
                }
            }
        }
    }

    /** Moves [id] from waiting to downloading, unless it was stopped meanwhile (in one atomic step). */
    private fun claim(id: Long): Boolean {
        var claimed = false
        live.update { current ->
            claimed = current[id] == AreaStatus.Queued
            if (claimed) current + (id to AreaStatus.Downloading(DownloadProgress(0, 0, 0, 0))) else current
        }
        return claimed
    }

    /**
     * The tiles of [bounds] as an area, and what downloading it would take. Far beyond the limits
     * (a zoomed-out map) the tiles are only counted, not listed: [AreaPlan.tiles] is then empty.
     */
    suspend fun planRegion(bounds: Bounds): AreaPlan {
        val rough = AreaPlanner.roughEstimate(bounds, source.layers)
        if (rough.openFreeMapTiles > AreaEstimate.OFM_MAX_TILES * FAR_OVER) return AreaPlan(bounds, emptySet(), rough)
        // Tens of thousands of tiles: listed off the main thread.
        return plan(bounds, withContext(Dispatchers.Default) { AreaPlanner.region(bounds, source.layers) })
    }

    /**
     * The corridor around a trail's [lines]: the base map and terrain within 2 km, plus [extraTiles]
     * (the terrain plugins ask for around the trail, as they plan it).
     */
    suspend fun planTrail(lines: List<List<LatLon>>, extraTiles: Set<TileKey> = emptySet()): AreaPlan {
        val layers = source.corridorLayers(TRAIL_RADIUS_M)
        return plan(AreaPlanner.bounds(lines), withContext(Dispatchers.Default) { AreaPlanner.corridor(lines, layers) + extraTiles })
    }

    private suspend fun plan(bounds: Bounds, tiles: Set<TileKey>): AreaPlan =
        AreaPlan(bounds, tiles, AreaEstimate.of(store.missing(tiles)))

    /** Keeps [plan] as an area and queues its download; returns the area's id. */
    suspend fun start(plan: AreaPlan, name: String?, kind: AreaKind = AreaKind.REGION, trailId: String? = null): Long {
        val id = store.createArea(name, kind, trailId, plan.bounds, plan.tiles)
        enqueue(id)
        refresh()
        return id
    }

    /** Continues an incomplete area. */
    fun resume(id: Long) = enqueue(id)

    private fun enqueue(id: Long) {
        if (live.value.containsKey(id)) return
        live.update { it + (id to AreaStatus.Queued) }
        queue.trySend(id)
    }

    /** Stops waiting or downloading; what is stored stays, and the area can be resumed. */
    fun stop(id: Long) {
        val current = running.value
        if (current?.first == id) current.second.cancel() else live.update { it - id }
    }

    /** Deletes the area and the tiles no other area uses. */
    suspend fun delete(id: Long) {
        stopAndWait(id)
        store.deleteArea(id)
        refresh()
    }

    /** Deletes the corridor kept for a trail, if any (when the trail itself is deleted). */
    suspend fun deleteTrail(trailId: String) {
        store.areas().filter { it.first.trailId == trailId }.forEach { delete(it.first.id) }
    }

    /** Deletes the corridors of all trails. */
    suspend fun deleteAllTrails() {
        store.areas().filter { it.first.kind == AreaKind.TRAIL }.forEach { delete(it.first.id) }
    }

    /**
     * Renames the area; [onlyIfUnnamed] names one that has no name yet (from the map, once it
     * shows the area), so a name the user gave, or one from the download, stays.
     */
    suspend fun rename(id: Long, name: String, onlyIfUnnamed: Boolean = false) {
        if (onlyIfUnnamed && store.areas().firstOrNull { it.first.id == id }?.first?.name != null) return
        store.rename(id, name)
        refresh()
    }

    /** Keeps a trail's corridor named like the trail. */
    suspend fun renameTrail(trailId: String, name: String) {
        store.areas().filter { it.first.trailId == trailId }.forEach { store.rename(it.first.id, name) }
        refresh()
    }

    private suspend fun stopAndWait(id: Long) {
        live.update { it - id }
        running.value?.takeIf { it.first == id }?.second?.let {
            it.cancel()
            it.join()
        }
    }

    private suspend fun download(id: Long) {
        val missing = store.missingTiles(id)
        live.update { if (it.containsKey(id)) it + (id to AreaStatus.Downloading(DownloadProgress(0, missing.size, 0, 0))) else it }
        val templates = source.templates()
        val result = downloader.fetch(missing, templates, source.offlineResources()) { p ->
            live.update { if (it.containsKey(id)) it + (id to AreaStatus.Downloading(p)) else it }
        }
        store.setComplete(id, result.failed == 0)
    }

    private suspend fun refresh() = refreshing.withLock {
        records.value = store.areas() to store.storedBytes()
    }

    private fun AreaRecord.status(usage: AreaUsage): AreaStatus =
        if (complete && usage.missingTiles == 0) AreaStatus.Complete else AreaStatus.Incomplete(usage.missingTiles)

    companion object {
        /** How far either side of a trail "Make available offline" keeps the map (docs/adr/0007). */
        const val TRAIL_RADIUS_M = 2_000.0

        /** Beyond this many times the limit, tiles already stored cannot bring an area within it. */
        private const val FAR_OVER = 4
    }
}
