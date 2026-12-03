package net.fernweh.ui

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class RouteTest {
    @Test
    fun showTabReplacesMapWithAnyTrail() {
        val onMap = NavBackStack<NavKey>(Route.Map("a"), Route.OfflineMaps)
        onMap.showTab(Route.Map(), TabMemory())
        assertEquals(listOf<NavKey>(Route.Map("a")), onMap.toList(), "the map tab keeps its trail and goes back to its start")
        val elsewhere = NavBackStack<NavKey>(Route.Library)
        elsewhere.showTab(Route.Map(), TabMemory())
        assertEquals(listOf<NavKey>(Route.Map()), elsewhere.toList())
    }

    @Test
    fun openTrailOnMapSelectsTheMapTab() {
        val stack = NavBackStack<NavKey>(Route.Library)
        stack.openTrailOnMap("x")
        assertEquals(listOf<NavKey>(Route.Map("x")), stack.toList())
    }

    @Test
    fun selectingOnTheMapUpdatesItsRouteInPlace() {
        val stack = NavBackStack<NavKey>(Route.Map(), Route.OfflineMaps)
        stack.selectOnMap("x", sheet = null)
        assertEquals(listOf<NavKey>(Route.Map("x"), Route.OfflineMaps), stack.toList())
        stack.selectOnMap(null, sheet = null)
        assertEquals(Route.Map(), stack.first())
    }

    @Test
    fun switchingTabsKeepsTheMapsTrailAndSheet() {
        val tabs = TabMemory()
        val stack = NavBackStack<NavKey>(Route.Map("a", sheet = "FULL"))
        stack.showTab(Route.Library, tabs)
        assertEquals(listOf<NavKey>(Route.Library), stack.toList())
        stack.showTab(Route.Map(), tabs)
        assertEquals(listOf<NavKey>(Route.Map("a", sheet = "FULL")), stack.toList(), "back on the map: same trail, same height")
    }

    @Test
    fun theSheetsHeightFollowsInTheRoute() {
        val stack = NavBackStack<NavKey>(Route.Map("a"))
        stack.selectOnMap("a", sheet = "PEEK")
        assertEquals(Route.Map("a", sheet = "PEEK"), stack.first())
        stack.selectOnMap(null, sheet = null)
        assertEquals(Route.Map(), stack.first())
    }

    @Test
    fun tabMemorySurvivesRecreation() {
        val memory = TabMemory().apply { map = Route.Map("a", sheet = "FULL") }
        val scope = object : androidx.compose.runtime.saveable.SaverScope {
            override fun canBeSaved(value: Any) = true
        }
        val saved = with(TabMemory.Saver) { scope.save(memory) }!!
        assertEquals(Route.Map("a", sheet = "FULL"), TabMemory.Saver.restore(saved)!!.map)
    }

    @Test
    fun everyRouteCanBeSaved() {
        // An unregistered route crashes the app when Android saves its state (in the background).
        val json = Json { serializersModule = routeConfiguration.serializersModule }
        val routes = listOf(
            Route.Map("a", "FULL"), Route.Library, Route.Settings, Route.OfflineMaps, Route.SelectArea,
            Route.Plugin("ridgelight"), Route.About, Route.Privacy, Route.Sources, Route.TerrainSources, Route.Accessibility,
            Route.Libraries,
        )
        for (route in routes) {
            val saved = json.encodeToString(PolymorphicSerializer(NavKey::class), route)
            assertEquals<NavKey>(route, json.decodeFromString(PolymorphicSerializer(NavKey::class), saved))
        }
    }
}
