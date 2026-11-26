package net.fernweh.plugins.ridgelight

import net.ridgelight.core.sun.SolarPosition
import kotlin.test.Test
import kotlin.test.assertTrue

/** Ridge Light's engine is reachable from the plugin (through the included ridge_light build). */
class EngineLinkTest {
    @Test
    fun sunIsUpAtNoonInLauterbrunnenInSummer() {
        // 2026-06-21 11:30 UTC, about local solar noon at 7.9° E.
        val sun = SolarPosition.at(1_782_041_400_000L, lat = 46.59, lon = 7.91)
        assertTrue(sun.altitude > 60, "altitude ${sun.altitude}")
    }
}
