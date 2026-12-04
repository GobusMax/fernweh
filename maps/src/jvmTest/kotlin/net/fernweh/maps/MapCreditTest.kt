package net.fernweh.maps

import kotlin.test.Test
import kotlin.test.assertEquals

class MapCreditTest {
    private val timer = CreditTimer()

    @Test
    fun showsAtFirst() = assertEquals(true, timer.visible(sinceStartMs = 0, touched = false))

    @Test
    fun goesAfterFiveSeconds() {
        assertEquals(true, timer.visible(sinceStartMs = 4_999, touched = false))
        assertEquals(false, timer.visible(sinceStartMs = 5_000, touched = false))
    }

    @Test
    fun goesAtTheFirstTouch() = assertEquals(false, timer.visible(sinceStartMs = 100, touched = true))

    @Test
    fun namesTheMapDataAndItsTiles() = assertEquals("© OpenMapTiles © OpenStreetMap", MAP_CREDIT)
}
