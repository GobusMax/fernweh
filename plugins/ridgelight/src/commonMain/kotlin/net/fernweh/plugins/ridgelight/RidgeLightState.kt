package net.fernweh.plugins.ridgelight

import net.ridgelight.core.analysis.SunResult
import net.ridgelight.core.analysis.SweepEntry
import net.ridgelight.core.weather.SkyLight
import net.ridgelight.core.weather.SkyReport

/** Where the cloud forecast stands for the shown result. */
internal sealed interface CloudStatus {
    /** Clouds aren't included. */
    data object Off : CloudStatus

    data object Loading : CloudStatus

    /** Included, from a forecast fetched at [fetchedAt]. */
    data class Ready(val fetchedAt: Long) : CloudStatus

    /** Not included, because of [reason] (no consent, offline, failed). */
    data class Unavailable(val reason: CloudOutcome) : CloudStatus

    /** The forecast doesn't reach the hike's hours (too far ahead, or past): terrain alone. */
    data object NotForDate : CloudStatus
}

/** The planned hike on one forecast day ([dayUtcNoon]: noon that day, phone time), terrain and clouds combined. */
internal data class DayEntry(val dayUtcNoon: Long, val combined: Map<SkyLight, Double>, val duration: Double) {
    val expectedSun: Double get() = SkyLight.expectedSun(combined)
}

/**
 * Everything Ridge Light's own section and profile draw, for the last analysed trail. Filled in
 * stages: the result (and sky), then [sweep] (start times that day), then [days] (with clouds:
 * the same start on each forecast day; empty when none covers it). Null fields are still coming.
 */
internal data class RidgeLightState(
    val trailId: String,
    val plan: RidgeLightPlan,
    val result: SunResult,
    val sky: SkyReport?,
    val clouds: CloudStatus,
    val sweep: List<SweepEntry>?,
    val days: List<DayEntry>?,
    val distances: DistanceMap,
)
