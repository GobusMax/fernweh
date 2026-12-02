package net.fernweh.core.record

import net.fernweh.core.geo.Geo

/** A position from the GPS: [time] in epoch milliseconds, [ele] above sea level, [accuracyM] horizontal (68 %). */
data class GpsFix(val lat: Double, val lon: Double, val ele: Double?, val time: Long, val accuracyM: Double?)

/** What a recording does with a fix. */
enum class FixDecision { SKIP, KEEP, KEEP_NEW_SEGMENT }

/**
 * Which fixes become track points (docs/plans/m1-step5-design.md): only accurate ones, in order,
 * only after a real step (standing still adds no distance from GPS jitter); a fix after a long GPS
 * gap starts a new segment, so no straight line is drawn across the gap. The gap is measured from
 * the last fix received ([lastFixAt]), not the last kept: standing still for a while isn't a gap.
 */
object PointFilter {
    const val MAX_ACCURACY_M = 30.0
    const val MIN_STEP_M = 5.0
    const val GAP_MS = 60_000L

    fun decide(fix: GpsFix, last: GpsFix?, lastFixAt: Long?): FixDecision {
        if ((fix.accuracyM ?: 0.0) > MAX_ACCURACY_M) return FixDecision.SKIP
        if (last == null) return FixDecision.KEEP
        if (fix.time <= last.time) return FixDecision.SKIP
        if (Geo.distance(last.lat, last.lon, fix.lat, fix.lon) < MIN_STEP_M) return FixDecision.SKIP
        return if (fix.time - (lastFixAt ?: last.time) >= GAP_MS) FixDecision.KEEP_NEW_SEGMENT else FixDecision.KEEP
    }
}
