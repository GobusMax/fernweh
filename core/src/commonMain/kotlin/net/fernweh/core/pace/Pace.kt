package net.fernweh.core.pace

import net.fernweh.core.track.Profile
import net.fernweh.core.track.Section
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A named hiking pace: a factor on signpost (DIN 33466) times. */
enum class PacePreset(val factor: Double) {
    FAST(0.75),
    BRISK(0.9),
    SIGNPOSTS(1.0),
    RELAXED(1.2),
    LEISURELY(1.4),
    ;

    val pace: Pace get() = Pace(factor)
}

/**
 * A hiking pace: any factor on signpost times from [MIN] to [MAX] in steps of [STEP] (the slider's),
 * named when it is a [preset]. Stored as the preset's name, so values saved before any factor was
 * possible still read, or else as the factor ("1.15").
 */
data class Pace(val factor: Double) {
    val preset: PacePreset? get() = PacePreset.entries.firstOrNull { abs(it.factor - factor) < SAME }

    val stored: String
        get() = preset?.name ?: (factor * HUNDRED).roundToInt().let { "${it / HUNDRED_INT}." + "${it % HUNDRED_INT}".padStart(2, '0') }

    companion object {
        const val MIN = 0.6
        const val MAX = 1.6
        const val STEP = 0.05
        val SIGNPOSTS = Pace(1.0)
        private const val STEPS_PER_UNIT = 20.0
        private const val SAME = 1e-3
        private const val HUNDRED = 100.0
        private const val HUNDRED_INT = 100

        /** The pace [stored] stands for; null when it is missing, unreadable or out of range. */
        fun of(stored: String?): Pace? {
            if (stored == null) return null
            PacePreset.entries.firstOrNull { it.name == stored }?.let { return it.pace }
            val factor = stored.toDoubleOrNull()?.takeIf { it.isFinite() && it in MIN - SAME..MAX + SAME } ?: return null
            return snapped(factor)
        }

        /** The step nearest to [factor], within [MIN]..[MAX]. */
        fun snapped(factor: Double): Pace {
            // Dividing whole steps by 20 gives the same double as the literal ("1.15"), so presets compare equal.
            val steps = (factor.coerceIn(MIN, MAX) * STEPS_PER_UNIT).roundToInt()
            return Pace(steps / STEPS_PER_UNIT)
        }
    }
}

/** Moving time without breaks; [usesElevation] is false when the trail has no elevations (distance only). */
data class TimeEstimate(val movingSeconds: Double, val usesElevation: Boolean, val pace: Pace)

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

    fun estimate(profile: Profile, sections: List<Section>, pace: Pace): TimeEstimate {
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
