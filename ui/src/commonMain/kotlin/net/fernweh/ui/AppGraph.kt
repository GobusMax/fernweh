package net.fernweh.ui

import net.fernweh.maps.MapServices
import net.fernweh.maps.TileSets
import net.fernweh.net.Gateway
import net.fernweh.net.HostRule

/**
 * The app's object graph, wired by hand (docs/adr/0001-stack.md). [dataDir] is the platform's
 * private files directory.
 */
class AppGraph(dataDir: String, appVersion: String, log: (String) -> Unit = {}) {
    /** Every host the app may contact, and why. Plugins add theirs through connectors (step 6). */
    val gateway = Gateway(
        userAgent = "Fernweh-Android/$appVersion",
        rules = listOf(
            HostRule(TileSets.OPENFREEMAP_HOST, purpose = "Base map"),
            HostRule(TileSets.MAPTERHORN_HOST, purpose = "Terrain"),
        ),
        onFailure = log,
    )

    val maps = MapServices(gateway, "$dataDir/tiles.db")

    /** Call once at app start, before any map is shown. */
    fun start() {
        maps.install()
    }
}
