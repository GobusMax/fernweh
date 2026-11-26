package net.fernweh.ui

import androidx.room3.RoomDatabase
import kotlin.time.Clock
import net.fernweh.core.id.HybridClock
import net.fernweh.data.FernwehDatabase
import net.fernweh.data.Library
import net.fernweh.data.buildLibraryDatabase
import net.fernweh.data.platformBlobFiles
import net.fernweh.maps.MapServices
import net.fernweh.maps.TileSets
import net.fernweh.net.Gateway
import net.fernweh.net.HostRule

/**
 * The app's object graph, wired by hand (docs/adr/0001-stack.md). [dataDir] is the platform's
 * private files directory; [database] is the platform's builder for the library database.
 */
class AppGraph(
    dataDir: String,
    appVersion: String,
    database: RoomDatabase.Builder<FernwehDatabase>,
    log: (String) -> Unit = {},
) {
    /** Every host the app may contact, and why. Plugins add theirs through connectors (step 6). */
    val gateway = Gateway(
        userAgent = "Fernweh-Android/$appVersion",
        rules = listOf(
            HostRule(TileSets.OPENFREEMAP_HOST, purpose = "Base map"),
            HostRule(TileSets.MAPTERHORN_HOST, purpose = "Terrain"),
        ),
        onFailure = log,
    )

    val maps = MapServices(gateway, "$dataDir/tiles/tiles.db")

    private val now = { Clock.System.now().toEpochMilliseconds() }

    val library = Library(database.buildLibraryDatabase(), platformBlobFiles("$dataDir/blobs"), HybridClock(now), now)

    val inbox = ImportInbox(library)

    /** Call once at app start, before any map is shown. */
    fun start() {
        maps.install()
    }
}
