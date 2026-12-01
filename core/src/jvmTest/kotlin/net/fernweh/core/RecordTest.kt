package net.fernweh.core

import net.fernweh.core.record.FixDecision
import net.fernweh.core.record.GpsFix
import net.fernweh.core.record.PointFilter
import net.fernweh.core.record.recordingTimeMs
import kotlin.test.Test
import kotlin.test.assertEquals

/** 1e-5° of latitude ≈ 1.11 m. */
private fun fix(northM: Double, time: Long, accuracy: Double? = 5.0) = GpsFix(46.5 + northM / 111_195.0, 7.9, 1500.0, time, accuracy)

class RecordTest {
    @Test
    fun firstFixIsKept() {
        assertEquals(FixDecision.KEEP, PointFilter.decide(fix(0.0, 0), last = null))
    }

    @Test
    fun inaccurateFixesAreSkipped() {
        assertEquals(FixDecision.SKIP, PointFilter.decide(fix(50.0, 1_000, accuracy = 31.0), last = fix(0.0, 0)))
        assertEquals(FixDecision.SKIP, PointFilter.decide(fix(0.0, 0, accuracy = 31.0), last = null), "not even as the first point")
        val unknownAccuracy = fix(50.0, 1_000, accuracy = null)
        assertEquals(FixDecision.KEEP, PointFilter.decide(unknownAccuracy, last = fix(0.0, 0)), "unknown accuracy: judged by distance")
    }

    @Test
    fun smallStepsAreSkipped() {
        assertEquals(FixDecision.SKIP, PointFilter.decide(fix(4.0, 1_000), last = fix(0.0, 0)))
        assertEquals(FixDecision.KEEP, PointFilter.decide(fix(6.0, 1_000), last = fix(0.0, 0)))
    }

    @Test
    fun aLongGapStartsANewSegment() {
        assertEquals(FixDecision.KEEP_NEW_SEGMENT, PointFilter.decide(fix(50.0, 61_000), last = fix(0.0, 0)))
        assertEquals(FixDecision.KEEP, PointFilter.decide(fix(50.0, 59_000), last = fix(0.0, 0)))
    }

    @Test
    fun pausesDontCount() {
        assertEquals(660_000L, recordingTimeMs(activeMs = 600_000, segmentStartedAt = 1_000, now = 61_000))
        assertEquals(600_000L, recordingTimeMs(activeMs = 600_000, segmentStartedAt = null, now = 99_000), "paused: the clock stands")
    }
}
