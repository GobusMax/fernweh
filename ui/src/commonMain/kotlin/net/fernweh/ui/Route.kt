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
    @Serializable
    data object Map : Route

    @Serializable
    data object Library : Route
}

val routeConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(Route.Map::class)
            subclass(Route.Library::class)
        }
    }
}
