package net.fernweh.plugins.ridgelight

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ComparisonsTest {
    @Test
    fun startTimesAreSweptInGroupsSoACancelledRunStopsBetweenThem() = runTest {
        var checks = 0
        val swept = mutableListOf<List<Long>>()
        val all = inGroups((1L..10L).toList(), size = 4, beforeEach = { checks++ }) { group ->
            swept += group
            group.map { it * 10 }
        }
        assertEquals((10L..100L step 10).toList(), all, "the same entries, in order")
        assertEquals(listOf(listOf(1L, 2L, 3L, 4L), listOf(5L, 6L, 7L, 8L), listOf(9L, 10L)), swept)
        assertEquals(3, checks, "a check before each group")
    }
}
