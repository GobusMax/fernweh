package net.fernweh.ui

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

    /** The map; [trailId] is the selected trail, so Back and a restored app show it again. */
    @Serializable
    data class Map(val trailId: String? = null) : Tab

    @Serializable
    data object Library : Tab

    @Serializable
    data object Settings : Tab

    @Serializable
    data object OfflineMaps : Route

    /** Full screen: the map with a frame to choose an area to download. */
    @Serializable
    data object SelectArea : Route
}

val routeConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(Route.Map::class)
            subclass(Route.Library::class)
            subclass(Route.Settings::class)
            subclass(Route.OfflineMaps::class)
            subclass(Route.SelectArea::class)
        }
    }
}

/**
 * Tabs are top-level: switching replaces the stack instead of growing it. Tapping the current tab
 * goes back to its start and keeps what it shows (the map keeps its selected trail).
 */
fun NavBackStack<NavKey>.showTab(route: Route.Tab) {
    val root = firstOrNull()
    if (root != null && root::class == route::class) {
        while (size > 1) removeAt(lastIndex)
        return
    }
    clear()
    add(route)
}

/** Shows a trail on the map (from the library): the map tab with that trail selected. */
fun NavBackStack<NavKey>.openTrailOnMap(id: String) {
    clear()
    add(Route.Map(id))
}

/** Keeps the map's route in step with its selection, without adding to the stack. */
fun NavBackStack<NavKey>.selectOnMap(id: String?) {
    val root = firstOrNull() as? Route.Map ?: return
    if (root.trailId != id) set(0, Route.Map(id))
}
