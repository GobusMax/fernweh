package net.fernweh.maps

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import net.fernweh.net.Gateway
import org.maplibre.compose.map.DefaultMapRuntime
import org.maplibre.compose.resource.ConnectivityMode
import org.maplibre.compose.resource.MapConnectivity

/** Everything the map needs, created once per app. Downloads run in [scope], which outlives screens. */
class MapServices(val gateway: Gateway, tileStorePath: String, scope: CoroutineScope, now: () -> Long, log: (String) -> Unit = {}) {
    private companion object {
        /** A failure keeps the banner up this long, so it doesn't flicker while tiles load. */
        const val MISSING_WINDOW_MS = 10_000L
    }

    val store = TileStore(tileStorePath, now)
    val baseMap = BaseMap(gateway, store)
    val offline = OfflineAreas(store, baseMap, AreaDownloader(gateway, store), scope, log)
    private val resources = MapResources(gateway, store)

    /** True while the map is missing tiles it could not load (see [missingTiles]). */
    val tilesMissing: StateFlow<Boolean> =
        missingTiles(resources.tileLoads, MISSING_WINDOW_MS).stateIn(scope, SharingStarted.Eagerly, false)

    /**
     * Routes all of MapLibre's requests through [MapResources]. MapLibre itself stays "online" so
     * it always asks; the gateway decides between the network and the store.
     */
    fun install() {
        DefaultMapRuntime.configure { resourceProvider = resources }
        MapConnectivity.mode = ConnectivityMode.ForceOnline
    }
}
