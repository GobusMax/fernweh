@file:OptIn(ExperimentalTrailAnalysis::class)

package net.fernweh.plugins.ridgelight

import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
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
import net.ridgelight.core.analysis.Light
import net.ridgelight.core.analysis.SunAnalyzer
import net.ridgelight.core.analysis.SunResult
import net.ridgelight.core.dem.ElevationTile
import net.ridgelight.core.dem.TerrainModel
import net.ridgelight.core.dem.TileKey
import net.ridgelight.core.pace.Din33466Pace
import net.ridgelight.core.route.Route
import net.ridgelight.core.route.RouteException
import net.ridgelight.core.route.SampledRoute
import net.ridgelight.core.route.TrackPoint

/**
 * The analysis: trail → route → terrain (from the host) → sampled route → schedule at the trail's
 * pace → light at each step for the planned start. The last trail's terrain and horizons are
 * kept, so a new start time is quick.
 */
class RidgeLightAnalysis internal constructor(private val now: () -> Long) : TrailAnalysisV1 {
    /** One trail, ready to be asked about any start time. */
    internal class Prepared(val key: String, val analyzer: SunAnalyzer, val distances: DistanceMap, val paceFactor: Double) {
        val schedule = Din33466Pace(factor = paceFactor).schedule(analyzer.route)
    }

    private val lock = Mutex()
    private val clouds = Clouds(now)
    private var last: Prepared? = null

    override fun analyse(trail: TrailSnapshot, plan: Map<String, String>, host: PluginHost): Flow<AnalysisEvent> = channelFlow {
        val p = RidgeLightPlan.from(plan, now())
        // One run at a time: a cancelled run's engine call finishes on its thread, and runs share the horizon cache.
        val (prepared, result) = lock.withLock {
            val prepared = last?.takeIf { it.key == keyOf(trail) }
                ?: prepare(trail, host)?.also { last = it }
                ?: return@channelFlow
            send(AnalysisEvent.Progress(Words.computing))
            prepared to prepared.analyzer.analyse(prepared.schedule, p.startUtc)
        }
        val sky = if (p.clouds) {
            send(AnalysisEvent.Progress(Words.loadingClouds))
            clouds.forecast(host, trail.id, result)
        } else {
            null
        }
        send(AnalysisEvent.Done(present(result, prepared.distances, p, host.language, sky)))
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

    private fun present(
        result: SunResult,
        distances: DistanceMap,
        plan: RidgeLightPlan,
        language: String,
        sky: CloudOutcome?,
    ): AnalysisResult {
        val stretches = result.runs.map {
            ClassedStretch(distances.trailDistance(it.startDistance), distances.trailDistance(it.endDistance), classOf(it.light))
        }
        val present = Light.entries.filter { result.seconds(it) > 0 }
        val shares = present.map { it to result.seconds(it) }
        val start = clockText(plan.startUtc)
        val arrival = plan.startUtc + (result.duration * MILLIS).toLong()
        val report = (sky as? CloudOutcome.Forecast)?.report
        val skyRows = Words.skyLights.mapNotNull { light -> report?.seconds(light)?.takeIf { it > 0 }?.let { light to it } }
        return AnalysisResult(
            stretches = stretches,
            legend = present.map { LegendEntry(classOf(it), Words.label(it).inLanguage(language), colourOf(it), patternOf(it)) },
            summary = shares.map { (light, s) -> row(Words.label(light), s, result.duration, language) } +
                skyRows.map { (light, s) -> row(Words.skyLabel(light), s, result.duration, language) },
            accessibleSummary = Words.accessible(start, shares, language) + Words.accessibleSky(report != null, skyRows, language),
            inputs = listOf(
                SummaryRow(Words.back.inLanguage(language), Words.about.inLanguage(language).replace("%s", clockText(arrival))),
                SummaryRow(Words.terrain.inLanguage(language), Words.terrainSource.inLanguage(language)),
                SummaryRow(Words.clouds.inLanguage(language), Words.cloudsInput(sky, language)),
            ),
        )
    }

    private fun row(label: Text, seconds: Double, total: Double, language: String): SummaryRow {
        val share = Words.percent(seconds / total, language)
        return SummaryRow(label.inLanguage(language), "${Words.duration(seconds)} ($share)")
    }

    internal companion object {
        private const val MILLIS = 1000

        fun classOf(light: Light): String = when (light) {
            Light.SUN -> "sun"
            Light.TERRAIN_SHADE -> "shade"
            Light.BELOW_HORIZON -> "dark"
            Light.UNKNOWN -> "unknown"
        }

        fun colourOf(light: Light): DataColour = when (light) {
            Light.SUN -> DataColour.SUN
            Light.TERRAIN_SHADE -> DataColour.SHADE
            Light.BELOW_HORIZON -> DataColour.NIGHT
            Light.UNKNOWN -> DataColour.UNKNOWN
        }

        /** Never colour alone: each class has its own line pattern too. */
        fun patternOf(light: Light): LinePattern = when (light) {
            Light.SUN -> LinePattern.SOLID
            Light.TERRAIN_SHADE -> LinePattern.DASHED
            Light.BELOW_HORIZON -> LinePattern.DOTTED
            Light.UNKNOWN -> LinePattern.DASH_DOT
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
