package net.fernweh.ui

import androidx.compose.ui.unit.dp
import net.fernweh.ui.map.floatingBottom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MapButtonsTest {
    @Test
    fun withRoomTheButtonsSitTheirMarginAboveTheSheet() {
        assertEquals(372.dp, floatingBottom(mapHeight = 900.dp, statusBar = 24.dp, covered = 300.dp, height = 108.dp, above = 72.dp))
    }

    @Test
    fun aTallSheetPushesThemUpOnlyToBelowTheStatusBar() {
        // An 800 dp phone, Ridge Light's profile at Half (75 %): they move closer to the sheet but stay on the map.
        assertEquals(660.dp, floatingBottom(mapHeight = 800.dp, statusBar = 24.dp, covered = 600.dp, height = 108.dp, above = 72.dp))
    }

    @Test
    fun atFullThereIsNoRoomAndTheyAreNotShown() {
        assertNull(floatingBottom(mapHeight = 800.dp, statusBar = 24.dp, covered = 760.dp, height = 108.dp, above = 72.dp))
    }
}
