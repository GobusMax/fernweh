package net.fernweh.plugins.ridgelight

import kotlin.test.Test
import kotlin.test.assertEquals

class RidgeLightPlanTest {
    @Test
    fun oldPlansStillRead() {
        val p = RidgeLightPlan.from(mapOf(RidgeLightPlan.START to "1000", RidgeLightPlan.CLOUDS to "true"), 0)
        assertEquals(RidgeLightPlan(1000, clouds = true), p)
        assertEquals(emptyList(), p.breaks)
        assertEquals(0L, p.forecastAfter)
    }

    @Test
    fun breaksRoundTrip() {
        val breaks = listOf(PlannedBreak(4200.0, 30), PlannedBreak(8800.0, 15))
        val plan = RidgeLightPlan(1000, clouds = false, breaks = breaks, forecastAfter = 77)
        assertEquals("4200.0:30;8800.0:15", plan.toMap()[RidgeLightPlan.BREAKS])
        assertEquals(plan, RidgeLightPlan.from(plan.toMap(), 0))
    }

    @Test
    fun unreadableBreaksAreIgnored() {
        val map = mapOf(
            RidgeLightPlan.START to "1000",
            RidgeLightPlan.BREAKS to "x:y;4200:30;;5000;-3:10;6000:0",
            RidgeLightPlan.FORECAST_AFTER to "z",
        )
        val p = RidgeLightPlan.from(map, 0)
        assertEquals(listOf(PlannedBreak(4200.0, 30)), p.breaks)
        assertEquals(0L, p.forecastAfter)
    }
}
