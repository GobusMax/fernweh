package net.fernweh.designsystem

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DataBandTest {
    /** What is seen of [intervals]: round caps add half a line width at each end of every dash. */
    private fun seen(intervals: FloatArray, roundCaps: Boolean) =
        intervals.mapIndexed { i, v -> if (!roundCaps) v else if (i % 2 == 0) v + 1f else v - 1f }

    @Test
    fun gapsStayOpenWithRoundCaps() {
        for (pattern in DataPattern.entries) {
            val round = pattern.intervals(roundCaps = true) ?: continue
            val gaps = seen(round, roundCaps = true).filterIndexed { i, _ -> i % 2 == 1 }
            assertTrue(gaps.all { it >= 1f }, "$pattern: gaps of $gaps line widths")
        }
    }

    @Test
    fun aPatternLooksTheSameWithEitherCap() {
        for (pattern in DataPattern.entries) {
            val butt = seen(pattern.intervals(roundCaps = false) ?: continue, roundCaps = false)
            val round = seen(pattern.intervals(roundCaps = true)!!, roundCaps = true)
            assertEquals(butt.size, round.size)
            butt.zip(round).forEach { (b, r) -> assertEquals(b, r, absoluteTolerance = 0.02f, message = "$pattern") }
        }
    }
}
