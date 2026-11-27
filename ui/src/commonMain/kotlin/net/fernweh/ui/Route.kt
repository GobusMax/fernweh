package net.fernweh.ui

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

    @Serializable
    data object Map : Tab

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
