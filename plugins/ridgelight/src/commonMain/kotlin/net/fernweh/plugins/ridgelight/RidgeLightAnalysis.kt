@file:OptIn(ExperimentalTrailAnalysis::class)

package net.fernweh.plugins.ridgelight

import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.fernweh.plugin.api.AnalysisEvent
import net.fernweh.plugin.api.AnalysisResult
import net.fernweh.plugin.api.ClassedStretch
import net.fernweh.plugin.api.DataColour
import net.fernweh.plugin.api.ExperimentalTrailAnalysis
import net.fernweh.plugin.api.LegendEntry
import net.fernweh.plugin.api.LinePattern
import net.fernweh.plugin.api.PluginHost
import net.fernweh.plugin.api.SummaryRow
import net.fernweh.plugin.api.Text
import net.fernweh.plugin.api.TrailAnalysisV1
import net.fernweh.plugin.api.TrailSnapshot
import net.ridgelight.core.analysis.SunAnalyzer
import net.ridgelight.core.analysis.SunResult
import net.ridgelight.core.dem.ElevationTile
import net.ridgelight.core.dem.TerrainModel
import net.ridgelight.core.dem.TileKey
import net.ridgelight.core.pace.Break
import net.ridgelight.core.pace.Din33466Pace
import net.ridgelight.core.pace.Schedule
import net.ridgelight.core.route.Route
import net.ridgelight.core.route.RouteException
import net.ridgelight.core.route.SampledRoute
import net.ridgelight.core.route.TrackPoint
import net.ridgelight.core.weather.RouteForecast
import net.ridgelight.core.weather.SkyLight
import net.ridgelight.core.weather.SkyModel
import net.ridgelight.core.weather.SkyReport

/**
 * The analysis: trail → route → terrain (from the host) → sampled route → schedule at the trail's
 * pace, with the planned breaks → light at each step for the planned start, combined with the
 * cloud forecast when the plan includes it. The last trail's terrain and horizons are kept, so a
 * new start time is quick. Besides the result for the host, [state] gets what Ridge Light's own
 * section draws: the engine's result, then other start times that day, then (with clouds) the same
 * start on each forecast day.
 */
class RidgeLightAnalysis internal constructor(
    private val now: () -> Long,
    private val state: MutableStateFlow<RidgeLightState?>,
) : TrailAnalysisV1 {
    /** One trail, ready to be asked about any start time. */
    internal class Prepared(val key: String, val analyzer: SunAnalyzer, val distances: DistanceMap, val paceFactor: Double) {
        private val walking = Din33466Pace(factor = paceFactor).schedule(analyzer.route)

        /** The walking schedule with [breaks]; those within 50 m of either end (or beyond) are left out. */
        fun schedule(breaks: List<PlannedBreak>): Schedule {
            val inside = breaks.filter { it.atM > distances.trailStart + END_M && it.atM < distances.trailEnd - END_M }
            if (inside.isEmpty()) return walking
            val stops = inside.map { Break(distances.engineDistance(it.atM), it.minutes * SECONDS_PER_MINUTE) }
            return walking.withBreaks(analyzer.route, stops)
        }
    }

    private val lock = Mutex()
    private val clouds = Clouds(now)
    private var last: Prepared? = null

    override fun analyse(trail: TrailSnapshot, plan: Map<String, String>, host: PluginHost): Flow<AnalysisEvent> = channelFlow {
        val p = RidgeLightPlan.from(plan, now())
        // One run at a time: a cancelled run's engine call finishes on its thread, and runs share the horizon cache.
        val (prepared, schedule, result) = lock.withLock {
            val prepared = last?.takeIf { it.key == keyOf(trail) }
                ?: run {
                    state.value = null // another trail, or the same one changed: nothing of the old one stays
                    prepare(trail, host)?.also { last = it }
                }
                ?: return@channelFlow
            send(AnalysisEvent.Progress(Words.computing))
            val schedule = prepared.schedule(p.breaks)
            Triple(prepared, schedule, prepared.analyzer.analyse(schedule, p.startUtc))
        }
        val shown = RidgeLightState(
            trail.id, p, result, sky = null, clouds = if (p.clouds) CloudStatus.Loading else CloudStatus.Off,
            sweep = null, days = null, distances = prepared.distances,
        )
        state.value = shown
        val outcome = if (p.clouds) {
            send(AnalysisEvent.Progress(Words.loadingClouds))
            clouds.forecast(host, trail.id, result.route, p.forecastAfter)
        } else {
            null
        }
        val forecast = (outcome as? CloudOutcome.Forecast)?.forecast
        val sky = forecast?.let { SkyReport.of(result, it) }
        val status = statusOf(outcome, sky)
        state.value = shown.copy(sky = sky, clouds = status)
        send(AnalysisEvent.Done(present(result, prepared.distances, p, host.language, sky, status)))
        lock.withLock { compare(prepared.analyzer, schedule, result, forecast) }
    }

    private fun statusOf(outcome: CloudOutcome?, sky: SkyReport?): CloudStatus = when (outcome) {
        null -> CloudStatus.Off
        is CloudOutcome.Forecast -> if (sky != null) CloudStatus.Ready(outcome.fetchedAt) else CloudStatus.NotForDate
        else -> CloudStatus.Unavailable(outcome)
    }

    /**
     * For Ridge Light's own pages, after the result: other start times that day, then (with a
     * forecast) the same start on each forecast day. Each lands in [state] only while it still
     * shows [result]; a cancelled run stops between groups of start times and between days.
     */
    private suspend fun ProducerScope<AnalysisEvent>.compare(
        analyzer: SunAnalyzer,
        schedule: Schedule,
        result: SunResult,
        forecast: RouteForecast?,
    ) {
        val skyAt = forecast?.let { SkyModel.skyAt(it, result.route) }
        val sweep = startTimes(analyzer, schedule, result.departureUtc, skyAt) { ensureActive() }
        ensureActive()
        state.update { s -> if (s?.result === result) s.copy(sweep = sweep) else s }
        if (forecast == null || skyAt == null) return
        val days = forecastDays(analyzer, schedule, result.departureUtc, now(), forecast, skyAt) { ensureActive() }
        state.update { s -> if (s?.result === result) s.copy(days = days) else s }
    }

    /** Route, terrain, sampled route; null after sending the problem when the trail can't be analysed. */
    private suspend fun ProducerScope<AnalysisEvent>.prepare(trail: TrailSnapshot, host: PluginHost): Prepared? {
        val parts = trail.points.groupBy { it.part }.entries.sortedBy { it.key }.map { (_, part) ->
            part.map { TrackPoint(it.lat, it.lon, it.ele ?: Double.NaN) }
        }
        val route = try {
            Route.ofSegments(parts)
        } catch (e: RouteException) {
            send(AnalysisEvent.Problem(problemFor(e.reason)))
            return null
        }
        send(AnalysisEvent.Progress(Words.loadingTerrain, 0.0))
        val terrain = host.terrain(RidgeLightPlugin.DESCRIPTOR.terrainNeeds, trail.points) { done, total ->
            if (total > 0) trySend(AnalysisEvent.Progress(Words.loadingTerrain, done.toDouble() / total))
        }
        if (terrain.missing > 0 || terrain.grids.isEmpty()) {
            send(AnalysisEvent.Problem(if (terrain.offline) Words.terrainOffline else Words.terrainFailed))
            return null
        }
        send(AnalysisEvent.Progress(Words.computing))
        val model = TerrainModel(terrain.grids.map { ElevationTile(TileKey(it.zoom, it.x, it.y), it.heights) })
        val sampled = SampledRoute.of(route, model)
        val analyzer = SunAnalyzer(sampled, model, runner = parallelRunner())
        return Prepared(keyOf(trail), analyzer, DistanceMap.of(trail.points), trail.paceFactor)
    }

    private fun problemFor(reason: RouteException.Reason): Text = when (reason) {
        RouteException.Reason.TOO_LONG -> Words.tooLong
        RouteException.Reason.BAD_COORDINATES -> Words.badCoordinates
        else -> Words.tooShort
    }

    /** For the host: stretches and legend in the combined classes (terrain alone without a [sky]), times and shares. */
    @Suppress("LongParameterList")
    private fun present(
        result: SunResult,
        distances: DistanceMap,
        plan: RidgeLightPlan,
        language: String,
        sky: SkyReport?,
        clouds: CloudStatus,
    ): AnalysisResult {
        val runs = sky?.stretches?.map { Triple(it.run.startDistance, it.run.endDistance, it.light) }
            ?: result.runs.map { Triple(it.startDistance, it.endDistance, SkyLight.of(it.light, null)) }
        val stretches = runs.filter { (from, to) -> to > from } // breaks stay in one place
            .map { (from, to, light) -> ClassedStretch(distances.trailDistance(from), distances.trailDistance(to), classOf(light)) }
        val totals = sky?.totals ?: SkyLight.ofTerrain(result.totals)
        val shares = SkyLight.entries.mapNotNull { light -> totals[light]?.takeIf { it > 0 }?.let { light to it } }
        val arrival = plan.startUtc + (result.duration * MILLIS).toLong()
        return AnalysisResult(
            stretches = stretches,
            legend = shares.map { (light) ->
                LegendEntry(classOf(light), Words.label(light).inLanguage(language), colourOf(light), patternOf(light))
            },
            summary = shares.map { (light, s) -> row(Words.label(light), s, result.duration, language) },
            accessibleSummary = Words.accessible(clockText(plan.startUtc), shares, language),
            inputs = listOf(
                SummaryRow(Words.back.inLanguage(language), Words.about.inLanguage(language).replace("%s", clockText(arrival))),
                SummaryRow(Words.terrain.inLanguage(language), Words.terrainSource.inLanguage(language)),
                SummaryRow(Words.clouds.inLanguage(language), Words.cloudsInput(clouds, language)),
            ),
        )
    }

    private fun row(label: Text, seconds: Double, total: Double, language: String): SummaryRow {
        val share = Words.percent(seconds / total, language)
        return SummaryRow(label.inLanguage(language), "${Words.duration(seconds)} ($share)")
    }

    internal companion object {
        private const val MILLIS = 1000
        private const val END_M = 50.0
        private const val SECONDS_PER_MINUTE = 60.0

        fun classOf(light: SkyLight): String = when (light) {
            SkyLight.SUN -> "sun"
            SkyLight.SUN_AND_CLOUDS -> "partly"
            SkyLight.CLOUDED -> "clouded"
            SkyLight.SHADE -> "shade"
            SkyLight.DARK -> "dark"
            SkyLight.UNKNOWN -> "unknown"
        }

        fun colourOf(light: SkyLight): DataColour = when (light) {
            SkyLight.SUN -> DataColour.SUN
            SkyLight.SUN_AND_CLOUDS -> DataColour.PARTLY_SUN
            SkyLight.CLOUDED -> DataColour.CLOUDED
            SkyLight.SHADE -> DataColour.SHADE
            SkyLight.DARK -> DataColour.NIGHT
            SkyLight.UNKNOWN -> DataColour.UNKNOWN
        }

        /** Each class has its own line pattern too, drawn when the user turns on high-contrast lines. */
        fun patternOf(light: SkyLight): LinePattern = when (light) {
            SkyLight.SUN -> LinePattern.SOLID
            SkyLight.SUN_AND_CLOUDS -> LinePattern.LONG_DASH
            SkyLight.CLOUDED -> LinePattern.DASH_DOT_DOT
            SkyLight.SHADE -> LinePattern.DASHED
            SkyLight.DARK -> LinePattern.DOTTED
            SkyLight.UNKNOWN -> LinePattern.DASH_DOT
        }

        /** Same trail, same points, same pace → same preparation. */
        fun keyOf(trail: TrailSnapshot): String {
            val first = trail.points.firstOrNull()
            val last = trail.points.lastOrNull()
            return listOf(trail.id, trail.points.size, first?.lat, first?.lon, last?.lat, last?.lon, last?.distanceM, trail.paceFactor)
                .joinToString("|")
        }
    }
}
