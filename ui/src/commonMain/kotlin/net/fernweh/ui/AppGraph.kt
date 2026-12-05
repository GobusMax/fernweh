package net.fernweh.ui

import androidx.room3.RoomDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Clock
import net.fernweh.core.id.HybridClock
import net.fernweh.core.track.ProfilePoint
import net.fernweh.data.FernwehDatabase
import net.fernweh.data.Library
import net.fernweh.data.PluginData
import net.fernweh.data.SavedView
import net.fernweh.data.Settings
import net.fernweh.ui.record.RecorderHost
import net.fernweh.ui.record.NoRecorder
import net.fernweh.ui.settings.AppLanguages
import net.fernweh.ui.settings.PhoneLanguageOnly
import net.fernweh.data.Recordings
import net.fernweh.data.buildLibraryDatabase
import net.fernweh.data.platformBlobFiles
import net.fernweh.maps.Bounds
import net.fernweh.maps.MapServices
import net.fernweh.maps.MapView
import net.fernweh.maps.TileKey
import net.fernweh.maps.TileSets
import net.fernweh.net.AlwaysOnline
import net.fernweh.net.ConnectionProblem
import net.fernweh.net.Gateway
import net.fernweh.net.NetworkMonitor
import net.fernweh.net.connectionProblem
import net.fernweh.net.HostRule
import net.fernweh.plugin.host.Connectors
import net.fernweh.ui.analysis.PluginServices
import net.fernweh.ui.analysis.shippedPlugins
import net.fernweh.plugins.ridgelight.RidgeLightPlugin

/**
 * The app's object graph, wired by hand (docs/adr/0001-stack.md). [dataDir] is the platform's
 * private files directory; [database] is the platform's builder for the library database.
 */
@Suppress("LongParameterList") // the platform's parts, handed in one by one (hand-wired graph)
class AppGraph(
    private val dataDir: String,
    /** The app's version name, for About and the User-Agent. */
    val appVersion: String,
    database: RoomDatabase.Builder<FernwehDatabase>,
    log: (String) -> Unit = {},
    network: NetworkMonitor = AlwaysOnline,
    /** The recording service; the platform provides it. */
    val recorder: RecorderHost = NoRecorder,
    /** The app's own language, where the platform keeps one (Android 13+). */
    val languages: AppLanguages = PhoneLanguageOnly,
    /** The build's list of open-source libraries (AboutLibraries' JSON); null where there is none. */
    val libraries: suspend () -> String? = { null },
) {
    /** The wall clock, in epoch milliseconds. */
    val now: () -> Long = { Clock.System.now().toEpochMilliseconds() }

    /** Work that outlives screens: offline area downloads. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The plugins the app ships; their descriptors are read now, their code only when used. */
    /** The shipped Ridge Light: its own section and profile on the trail sheet read this instance. */
    val ridgeLight = RidgeLightPlugin(now)
    private val registry = shippedPlugins(log, ridgeLight)

    /** Every host the app may contact, and why; plugins' hosts come from their declared connectors. */
    val gateway = Gateway(
        userAgent = "Fernweh-Android/$appVersion",
        rules = listOf(
            HostRule(TileSets.OPENFREEMAP_HOST, purpose = "Base map"),
            HostRule(TileSets.MAPTERHORN_HOST, purpose = "Terrain"),
        ) + Connectors.hostRules(registry.descriptors),
        onFailure = log,
    )

    val maps = MapServices(gateway, "$dataDir/tiles/tiles.db", scope, now, log)

    private val db = database.buildLibraryDatabase()

    val library = Library(db, platformBlobFiles("$dataDir/blobs"), HybridClock(now), now)

    /** The user's settings (pace, last map view), in the library database. */
    val settings = Settings(db)

    /** The recording in progress, shared by the screen and the recording service. */
    val recordings = Recordings(db, library, now)

    val inbox = ImportInbox(library)

    /** The plugin host's services: runs, consent, plans, terrain (docs/adr/0010-plugin-host.md). */
    val plugins = PluginServices(registry, gateway, maps.store, settings, PluginData(db, now), log)

    /**
     * Why the map is missing tiles, for the no-connection banner; null while it has what it needs
     * (docs/plans/m1-step4-design.md, goal 9).
     */
    val connectionProblem: StateFlow<ConnectionProblem?> =
        combine(gateway.offline, network.available, gateway.failing, maps.tilesMissing) { off, visible, failing, missing ->
            if (missing) connectionProblem(off, visible, failing) else null
        }.stateIn(scope, SharingStarted.Eagerly, null)

    /** Where the map looks; screens with a map start here and leave it where the user left it. */
    val mapView = MutableStateFlow(MapView(lat = 46.593, lon = 7.908, zoom = 12.5))

    /** An area the map should show whole when it opens next ("Show on map"); consumed by the map. */
    val showOnMap = MutableStateFlow<MapTarget?>(null)

    /** The terrain plugins ask for around a trail's profile points, kept when it is made available offline. */
    fun pluginTerrainTiles(points: List<ProfilePoint>): Set<TileKey> = plugins.terrainTiles(points)

    /** Free space where offline maps are stored. */
    fun freeBytes(): Long = usableBytes(dataDir)

    private val _mapViewReady = MutableStateFlow(false)

    /** True once the saved map view is read; maps wait for it, so they open where they were left. */
    val mapViewReady: StateFlow<Boolean> = _mapViewReady.asStateFlow()

    /**
     * Remembers where the map looks, for the next start. Writes are conflated: the last view is
     * stored once the camera has rested for a moment (follow-me moves it every second).
     */
    fun saveMapView(view: MapView) {
        mapView.value = view
    }

    /** Call once at app start, before any map is shown. */
    fun start() {
        maps.install()
        scope.launch { loadMapView() }
    }

    /**
     * Reads the saved map view, "Work offline" and the plugins turned off, then keeps saving changes (one writer each, so
     * no older value wins). Maps wait for this, so nothing is requested before Work offline is known.
     */
    @OptIn(FlowPreview::class)
    internal suspend fun loadMapView() {
        if (_mapViewReady.value) return
        var offline = settings.workOffline()
        // Set only if still untouched: a switch flipped while this was read is the newer choice (and is stored below).
        gateway.offline.compareAndSet(false, offline)
        scope.launch {
            gateway.offline.collect {
                if (it != offline) {
                    settings.setWorkOffline(it)
                    offline = it
                }
            }
        }
        // Plugins the user turned off stay off from the start: no run, no request, before the map shows.
        plugins.loadTurnedOff()
        settings.mapView()?.let { mapView.value = MapView(it.lat, it.lon, it.zoom) }
        var stored = mapView.value
        _mapViewReady.value = true
        scope.launch {
            // The state flow hands over its current value, so a view set before this collects isn't lost.
            mapView.debounce(SAVE_AFTER_MS).collect {
                if (it != stored) {
                    settings.setMapView(SavedView(it.lat, it.lon, it.zoom))
                    stored = it
                }
            }
        }
    }

    private companion object {
        const val SAVE_AFTER_MS = 2_000L
    }
}

/**
 * Where the map should look next: [bounds] shown whole; [nameAreaId], an offline area without a
 * name, is named after what the map then shows there.
 */
data class MapTarget(val bounds: Bounds, val nameAreaId: Long? = null)
