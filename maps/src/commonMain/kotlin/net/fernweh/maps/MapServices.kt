package net.fernweh.maps

import net.fernweh.net.Gateway
import org.maplibre.compose.map.DefaultMapRuntime
import org.maplibre.compose.resource.ConnectivityMode
import org.maplibre.compose.resource.MapConnectivity

/** Everything the map needs, created once per app. */
class MapServices(val gateway: Gateway, tileStorePath: String) {
    val store = TileStore(tileStorePath)
    val baseMap = BaseMap(gateway, store)
    val downloader = AreaDownloader(gateway, store)

    /**
     * Routes all of MapLibre's requests through [MapResources]. MapLibre itself stays "online" so
     * it always asks; the gateway decides between the network and the store.
     */
    fun install() {
        DefaultMapRuntime.configure { resourceProvider = MapResources(gateway, store) }
        MapConnectivity.mode = ConnectivityMode.ForceOnline
    }
}
