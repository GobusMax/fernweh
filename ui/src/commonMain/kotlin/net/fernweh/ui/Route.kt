package net.fernweh.ui

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/** The app's destinations. Every route is registered in [routeConfiguration] (no reflection on iOS). */
@Serializable
sealed interface Route : NavKey {
    /** Top-level destinations, one per tab. */
    sealed interface Tab : Route

    /**
     * The map; [trailId] is the selected trail and [sheet] its sheet's height (a `SheetHeight`
     * name), so Back, a restored app and a return from another tab show them again.
     */
    @Serializable
    data class Map(val trailId: String? = null, val sheet: String? = null) : Tab

    @Serializable
    data object Library : Tab

    @Serializable
    data object Settings : Tab

    @Serializable
    data object OfflineMaps : Route

    /** Full screen: the map with a frame to choose an area to download. */
    @Serializable
    data object SelectArea : Route

    /** A plugin's page in Settings: what it adds and sends, its consent switches. */
    @Serializable
    data class Plugin(val id: String) : Route

    @Serializable
    data object About : Route

    @Serializable
    data object Privacy : Route

    @Serializable
    data object Sources : Route

    @Serializable
    data object TerrainSources : Route

    @Serializable
    data object Accessibility : Route

    @Serializable
    data object Libraries : Route
}

val routeConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(Route.Map::class)
            subclass(Route.Library::class)
            subclass(Route.Settings::class)
            subclass(Route.OfflineMaps::class)
            subclass(Route.SelectArea::class)
            subclass(Route.Plugin::class)
            subclass(Route.About::class)
            subclass(Route.Privacy::class)
            subclass(Route.Sources::class)
            subclass(Route.TerrainSources::class)
            subclass(Route.Accessibility::class)
            subclass(Route.Libraries::class)
        }
    }
}

/** What a tab showed when the user left it: the map's trail and sheet height. Saved with the app's state. */
class TabMemory {
    var map: Route.Map = Route.Map()

    companion object {
        val Saver: Saver<TabMemory, Any> = listSaver(
            save = { listOf(it.map.trailId, it.map.sheet) },
            restore = { TabMemory().apply { map = Route.Map(it[0], it[1]) } },
        )
    }
}

/**
 * Tabs are top-level: switching replaces the stack instead of growing it. Tapping the current tab
 * goes back to its start and keeps what it shows; coming back to the map shows what it showed
 * when the user left it ([memory]).
 */
fun NavBackStack<NavKey>.showTab(route: Route.Tab, memory: TabMemory) {
    val root = firstOrNull()
    if (root != null && root::class == route::class) {
        while (size > 1) removeAt(lastIndex)
        return
    }
    (root as? Route.Map)?.let { memory.map = it }
    clear()
    add(if (route is Route.Map) memory.map else route)
}

/** Shows the map with nothing selected (to show an area on it). */
fun NavBackStack<NavKey>.showMap() {
    clear()
    add(Route.Map())
}

/** Shows a trail on the map (from the library): the map tab with that trail selected. */
fun NavBackStack<NavKey>.openTrailOnMap(id: String) {
    clear()
    add(Route.Map(id))
}

/** Keeps the map's route in step with its selection and sheet height, without adding to the stack. */
fun NavBackStack<NavKey>.selectOnMap(id: String?, sheet: String?) {
    val root = firstOrNull() as? Route.Map ?: return
    val now = Route.Map(id, sheet.takeIf { id != null })
    if (root != now) set(0, now)
}
