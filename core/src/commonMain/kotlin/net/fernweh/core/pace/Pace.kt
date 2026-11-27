package net.fernweh.core.pace

import net.fernweh.core.track.Profile
import net.fernweh.core.track.Section
import kotlin.math.max
import kotlin.math.min

/** A hiking pace: a factor on signpost (DIN 33466) times. The user picks one in Settings. */
enum class PacePreset(val factor: Double) {
    FAST(0.75),
    BRISK(0.9),
    SIGNPOSTS(1.0),
    RELAXED(1.2),
    LEISURELY(1.4),
}

/** Moving time without breaks; [usesElevation] is false when the trail has no elevations (distance only). */
data class TimeEstimate(val movingSeconds: Double, val usesElevation: Boolean, val pace: PacePreset)

/**
 * DIN 33466 hiking time, the standard behind signposted times in Germany, Austria and
 * Switzerland (as in Ridge Light's `Din33466Pace`): horizontal time at 4 km/h and vertical time
 * at 300 m/h up and 500 m/h down are computed separately, and the total is the larger plus half
 * the smaller. Applied per section, so steep and flat stretches each get their own rate; the
 * climbs and drops are the smoothed ones of [net.fernweh.core.track.Sections]. Stretches without
 * elevation count horizontally only.
 */
object Din33466 {
    const val HORIZONTAL_KMH = 4.0
    const val ASCENT_M_PER_H = 300.0
    const val DESCENT_M_PER_H = 500.0
    private const val SECONDS_PER_HOUR = 3600.0
    private const val METRES_PER_KM = 1000.0

    fun estimate(profile: Profile, sections: List<Section>, pace: PacePreset): TimeEstimate {
        val inSections = sections.sumOf { hours(it.lengthM, it.ascentM, it.descentM) }
        val outside = (profile.lengthM - sections.sumOf { it.lengthM }).coerceAtLeast(0.0)
        val total = (inSections + hours(outside, 0.0, 0.0)) * SECONDS_PER_HOUR * pace.factor
        return TimeEstimate(total, usesElevation = sections.isNotEmpty(), pace = pace)
    }

    private fun hours(lengthM: Double, ascentM: Double, descentM: Double): Double {
        val horizontal = lengthM / METRES_PER_KM / HORIZONTAL_KMH
        val vertical = ascentM / ASCENT_M_PER_H + descentM / DESCENT_M_PER_H
        return max(horizontal, vertical) + min(horizontal, vertical) / 2
    }
}
