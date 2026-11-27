package net.fernweh.ui

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import kotlin.test.Test
import kotlin.test.assertEquals

class RouteTest {
    @Test
    fun showTabReplacesMapWithAnyTrail() {
        val onMap = NavBackStack<NavKey>(Route.Map("a"), Route.OfflineMaps)
        onMap.showTab(Route.Map())
        assertEquals(listOf<NavKey>(Route.Map("a")), onMap.toList(), "the map tab keeps its trail and goes back to its start")
        val elsewhere = NavBackStack<NavKey>(Route.Library)
        elsewhere.showTab(Route.Map())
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
        stack.selectOnMap("x")
        assertEquals(listOf<NavKey>(Route.Map("x"), Route.OfflineMaps), stack.toList())
        stack.selectOnMap(null)
        assertEquals(Route.Map(), stack.first())
    }
}
