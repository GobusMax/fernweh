package net.fernweh.plugins.ridgelight.ui

import net.fernweh.designsystem.DataClass
import net.fernweh.designsystem.DataPattern
import net.fernweh.plugins.ridgelight.DayEntry
import net.fernweh.plugins.ridgelight.RidgeLightAnalysis
import net.fernweh.plugins.ridgelight.RidgeLightState
import net.ridgelight.core.analysis.BreakLight
import net.ridgelight.core.analysis.Light
import net.ridgelight.core.analysis.SunResult
import net.ridgelight.core.analysis.SweepEntry
import net.ridgelight.core.weather.SkyLight
import net.ridgelight.core.weather.SkyReport

/** Below this much expected sun, no start time is called the best. */
private const val BEST_START_MIN_SECONDS = 60.0

/** Below this much expected sun, no day is called the best. */
private const val BEST_DAY_MIN_SECONDS = 600.0

/** Seconds after departure at which the light (terrain and clouds combined) changes. */
internal fun lightChanges(result: SunResult, sky: SkyReport?): List<Double> {
    val steps = result.route.steps
    fun light(i: Int) = SkyLight.of(result.samples[i].light, sky?.stepSky?.get(i)?.sky)
    return (1 until steps.size).filter { light(it) != light(it - 1) }.map { result.secondsAt(steps[it].start.distance) }
}

/**
 * The break the hiker takes at [m] metres along the trail (its own distances), if any. The engine
 * holds a break at the route node nearest its planned place, so the whole stretch nearest that
 * node belongs to it.
 */
internal fun breakAtTrailM(state: RidgeLightState, m: Double): BreakLight? {
    val d = state.distances.engineDistance(m)
    val nodes = state.result.route.nodes
    return state.result.breaks.firstOrNull { b ->
        val k = b.stop.node
        val from = (nodes[maxOf(k - 1, 0)].distance + nodes[k].distance) / 2
        val to = (nodes[k].distance + nodes[minOf(k + 1, nodes.lastIndex)].distance) / 2
        d >= from && d <= to
    }
}

/**
 * When the hiker passes [m] metres along the trail (its own distances; gaps between parts left
 * out); at a break, when they stop there, so the readout shows the break.
 */
internal fun secondsAtTrailM(state: RidgeLightState, m: Double): Double =
    breakAtTrailM(state, m)?.stop?.startSeconds ?: state.result.secondsAt(state.distances.engineDistance(m))

/** Where along the trail (its own distances) the hiker is [s] seconds after departure. */
internal fun trailMAtSeconds(state: RidgeLightState, s: Double): Double =
    state.distances.trailDistance(state.result.momentAt(s.coerceIn(0.0, state.result.duration)).distance)

/** The start with the most expected sun (sun between clouds counts half), if it has a minute of it. */
internal fun bestStart(sweep: List<SweepEntry>): SweepEntry? =
    sweep.maxByOrNull { it.expectedSun }?.takeIf { it.expectedSun >= BEST_START_MIN_SECONDS }

/** The day with the most expected sun, if it has ten minutes of it. */
internal fun bestDay(days: List<DayEntry>): DayEntry? =
    days.maxByOrNull { it.expectedSun }?.takeIf { it.expectedSun >= BEST_DAY_MIN_SECONDS }

/** The host's colour class for a light, terrain and clouds combined. */
internal fun SkyLight.dataClass(): DataClass = when (this) {
    SkyLight.SUN -> DataClass.SUN
    SkyLight.SUN_AND_CLOUDS -> DataClass.PARTLY_SUN
    SkyLight.CLOUDED -> DataClass.CLOUDED
    SkyLight.SHADE -> DataClass.SHADE
    SkyLight.DARK -> DataClass.NIGHT
    SkyLight.UNKNOWN -> DataClass.UNKNOWN
}

/** The terrain's light alone (the Terrain bar). */
internal fun Light.dataClass(): DataClass = SkyLight.of(this, null).dataClass()

/** The line pattern the plugin declares for a light (drawn with high-contrast lines on). */
internal fun SkyLight.dataPattern(): DataPattern = DataPattern.valueOf(RidgeLightAnalysis.patternOf(this).name)
