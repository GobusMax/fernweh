package net.fernweh.maps

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.transformLatest
import net.fernweh.net.FetchResult
import net.fernweh.net.Gateway
import net.fernweh.net.Refusal
import org.maplibre.compose.resource.MapResourceError
import org.maplibre.compose.resource.MapResourceKind
import org.maplibre.compose.resource.MapResourceLoad
import org.maplibre.compose.resource.MapResourceLoadRequest
import org.maplibre.compose.resource.MapResourceProvider
import org.maplibre.compose.resource.MapResourceRequest

/**
 * Loads every resource MapLibre asks for, so the engine never opens a connection itself
 * (docs/adr/0006-map-plumbing.md). Stored tiles come first; anything else goes through the
 * [gateway], which enforces declared hosts, the offline switch, the User-Agent and the parallel
 * limit. Styles, TileJSON, glyphs and sprites are kept in the [store] when fetched, so maps of
 * downloaded areas draw offline. Glyphs and sprites are served from the store once there; the
 * style's TileJSON is revalidated while online and served from the store otherwise.
 */
class MapResources(private val gateway: Gateway, private val store: TileStore) : MapResourceProvider {

    private val _tileLoads = MutableSharedFlow<TileLoad>(extraBufferCapacity = TILE_EVENTS)

    /** How each tile load ended, for [missingTiles]. */
    val tileLoads: SharedFlow<TileLoad> = _tileLoads.asSharedFlow()

    override fun accepts(request: MapResourceRequest): Boolean =
        request.url.startsWith("https://") || request.url.startsWith("http://")

    override suspend fun load(request: MapResourceLoadRequest): MapResourceLoad =
        resolve(request.url, request.kind, request.priorEtag, hasPriorData = request.priorData != null)

    /**
     * [load] in testable form (the engine's request type cannot be built outside the library).
     * MapLibre may pass the ETag of a cached copy without the copy itself; asking the server
     * "not modified?" then leaves nothing to answer with, so the ETag is only used with its data.
     */
    internal suspend fun resolve(url: String, kind: MapResourceKind, priorEtag: String?, hasPriorData: Boolean): MapResourceLoad {
        val key = TileSets.keyOf(url)
        val etag = priorEtag.takeIf { hasPriorData }
        return if (key != null) tile(url, key, etag, hasPriorData) else resource(url, kind, etag, hasPriorData)
    }

    /**
     * Stored tiles are final (stored empty: the provider has none there); others are fetched and
     * not stored (MapLibre's ambient cache keeps them).
     */
    private suspend fun tile(url: String, key: TileKey, priorEtag: String?, hasPriorData: Boolean): MapResourceLoad {
        val stored = store.tile(key)?.let { if (it.isEmpty()) MapResourceLoad.NoContent() else MapResourceLoad.Bytes(it) }
        val fromStore = stored != null
        val load = stored
            ?: when (val result = gateway.get(url, ifNoneMatch = priorEtag)) {
                is FetchResult.Ok -> MapResourceLoad.Bytes(result.bytes, etag = result.etag)
                FetchResult.NotModified -> if (hasPriorData) MapResourceLoad.NotModified() else notModifiedWithoutBody()
                FetchResult.NotFound -> MapResourceLoad.NoContent()
                else -> result.toFailure()
            }
        _tileLoads.tryEmit(
            when {
                load is MapResourceLoad.Failed -> TileLoad.FAILED
                fromStore -> TileLoad.STORED
                else -> TileLoad.NETWORK
            },
        )
        return load
    }

    /** Styles, TileJSON, glyphs and sprites are kept, so maps of downloaded areas draw offline. */
    private suspend fun resource(url: String, kind: MapResourceKind, priorEtag: String?, hasPriorData: Boolean): MapResourceLoad {
        val stored = store.resource(url)
        // Glyphs and sprites never change under the same URL: the stored copy is final.
        if (stored != null && kind.isImmutable()) return stored.toLoad()
        return when (val result = gateway.get(url, ifNoneMatch = priorEtag ?: stored?.etag)) {
            is FetchResult.Ok -> {
                if (kind.isKept()) store.putResource(url, result.bytes, result.etag)
                MapResourceLoad.Bytes(result.bytes, etag = result.etag)
            }
            FetchResult.NotModified -> if (hasPriorData) MapResourceLoad.NotModified() else stored?.toLoad() ?: notModifiedWithoutBody()
            FetchResult.NotFound -> MapResourceLoad.Failed(MapResourceError.NotFound, "not found")
            else -> stored?.toLoad() ?: result.toFailure()
        }
    }
}

private fun StoredResource.toLoad() = MapResourceLoad.Bytes(bytes, etag = etag)

private fun notModifiedWithoutBody() = MapResourceLoad.Failed(MapResourceError.Other, "not modified, but nothing stored")

private fun FetchResult.toFailure(): MapResourceLoad.Failed = when (this) {
    is FetchResult.Refused -> MapResourceLoad.Failed(
        MapResourceError.Connection,
        if (reason == Refusal.OFFLINE) "offline" else "refused: $reason",
    )
    is FetchResult.Failed -> MapResourceLoad.Failed(status.toError(), message)
    else -> MapResourceLoad.Failed(MapResourceError.Other, toString())
}

private fun MapResourceKind.isImmutable() =
    this == MapResourceKind.Glyphs || this == MapResourceKind.SpriteJson || this == MapResourceKind.SpriteImage

private fun MapResourceKind.isKept() = this != MapResourceKind.Tile && this != MapResourceKind.Image

private fun Int?.toError() = when {
    this == null -> MapResourceError.Connection
    this == HTTP_TOO_MANY_REQUESTS -> MapResourceError.RateLimit
    this >= HTTP_SERVER_ERROR -> MapResourceError.Server
    else -> MapResourceError.Other
}

/** How a tile load ended. */
enum class TileLoad { FAILED, STORED, NETWORK }

/**
 * Whether the map is missing tiles: true from a failed load until [windowMs] pass without another
 * failure, or until a tile arrives from the network (connected again). Tiles from the store don't
 * clear it: at the edge of a downloaded area they load beside the missing ones.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun missingTiles(loads: Flow<TileLoad>, windowMs: Long): Flow<Boolean> = loads
    .filter { it != TileLoad.STORED }
    .transformLatest { load ->
        if (load == TileLoad.FAILED) {
            emit(true)
            delay(windowMs)
        }
        emit(false)
    }

private const val TILE_EVENTS = 64
private const val HTTP_TOO_MANY_REQUESTS = 429
private const val HTTP_SERVER_ERROR = 500
