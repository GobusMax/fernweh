@file:OptIn(ExperimentalTrailAnalysis::class)

package net.fernweh.plugins.ridgelight

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import net.fernweh.plugin.api.AnalysisEvent
import net.fernweh.plugin.api.AnalysisResult
import net.fernweh.plugin.api.ExperimentalTrailAnalysis
import net.fernweh.plugin.api.SnapshotPoint
import net.fernweh.plugin.api.TrailSnapshot
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import net.fernweh.plugin.api.ConnectorResult
import net.fernweh.plugin.api.DataColour
import net.fernweh.plugin.api.LinePattern
import net.ridgelight.core.weather.SkyLight
import kotlin.test.assertTrue

class RidgeLightAnalysisTest {
    private val locale = java.util.Locale.getDefault()

    @kotlin.test.BeforeTest
    fun ukTimes() = java.util.Locale.setDefault(java.util.Locale.UK)

    @kotlin.test.AfterTest
    fun restore() = java.util.Locale.setDefault(locale)

    private val plugin = RidgeLightPlugin { NOW }
    private val analysis = plugin.trailAnalysis()

    private fun start(iso: String) = mapOf(RidgeLightPlan.START to ZonedDateTime.parse(iso).toInstant().toEpochMilli().toString())

    private suspend fun result(trail: TrailSnapshot, plan: Map<String, String>, host: FakeHost): AnalysisResult {
        val events = analysis.analyse(trail, plan, host).toList()
        return assertIs<AnalysisEvent.Done>(events.last(), "$events").result
    }

    @Test
    fun sunnyRidgeIsSun() = runTest {
        val r = result(straightTrail(), start("2026-06-21T11:00:00+02:00"), FakeHost())
        assertEquals(listOf("sun"), r.stretches.map { it.classId }.distinct())
        assertEquals(0.0, r.stretches.first().fromM)
        assertEquals(2_950.0, r.stretches.last().toM, 1.0)
        assertEquals("Sun", r.legend.single().label)
        assertTrue(r.summary.first().value.endsWith("(100%)"), r.summary.toString())
        assertTrue(r.accessibleSummary.startsWith("Estimate for a start at 11:00: sun for "), r.accessibleSummary)
    }

    @Test
    fun valleyBehindAWallIsShade() = runTest {
        // A 3,000 m wall 1 km south of the trail; the December sun stays below 20°.
        val host = FakeHost(height = { lat, _ -> if (lat < 46.59) 4_000.0 else 1_000.0 })
        val r = result(straightTrail(), start("2026-12-21T12:00:00+01:00"), host)
        assertEquals(listOf("shade"), r.stretches.map { it.classId }.distinct())
        assertEquals("Terrain shade", r.legend.single().label)
    }

    @Test
    fun nightIsDark() = runTest {
        val r = result(straightTrail(), start("2026-12-21T22:00:00+01:00"), FakeHost())
        assertEquals(listOf("dark"), r.stretches.map { it.classId }.distinct())
        assertEquals("Sun below horizon", r.legend.single().label)
    }

    @Test
    fun progressStagesComeFirst() = runTest {
        val events = analysis.analyse(straightTrail(), start("2026-06-21T11:00:00+02:00"), FakeHost()).toList()
        val stages = events.filterIsInstance<AnalysisEvent.Progress>().map { it.stage.en }.distinct()
        assertEquals(listOf("Loading terrain", "Computing sun and shade"), stages)
        assertIs<AnalysisEvent.Done>(events.last())
    }

    @Test
    fun tooShortTrailIsRefused() = runTest {
        val one = TrailSnapshot("t", "One point", listOf(SnapshotPoint(0.0, 46.6, 7.9, null, 0)), 1.0)
        val event = analysis.analyse(one, emptyMap(), FakeHost()).toList().single()
        assertEquals("This trail is too short to analyse.", assertIs<AnalysisEvent.Problem>(event).reason.en)
        val none = TrailSnapshot("t", "Empty", emptyList(), 1.0)
        assertIs<AnalysisEvent.Problem>(analysis.analyse(none, emptyMap(), FakeHost()).toList().single())
    }

    @Test
    fun missingTerrainIsReported() = runTest {
        val offline = analysis.analyse(straightTrail(), emptyMap(), FakeHost(missing = 3, offline = true)).toList().last()
        assertTrue(assertIs<AnalysisEvent.Problem>(offline).reason.en.contains("isn’t on your phone"))
        val failed = analysis.analyse(straightTrail(), emptyMap(), FakeHost(missing = 3)).toList().last()
        assertTrue(assertIs<AnalysisEvent.Problem>(failed).reason.en.startsWith("Couldn’t load"))
    }

    @Test
    fun stretchesUseTheTrailsDistances() = runTest {
        // Two parts 1 km apart: the trail's distance leaves the gap out, the engine's doesn't.
        val trail = straightTrail(parts = 2, gapM = 1_000.0)
        val r = result(trail, start("2026-06-21T11:00:00+02:00"), FakeHost())
        assertEquals(trail.points.last().distanceM, r.stretches.last().toM, 1.0)
    }

    @Test
    fun asksForTheDeclaredTerrainOnly() = runTest {
        val host = FakeHost()
        result(straightTrail(), start("2026-06-21T11:00:00+02:00"), host)
        assertEquals(plugin.descriptor.terrainNeeds, host.asked.single())
    }

    @Test
    fun theDefaultStartIsTheNextNineOClock() {
        val zone = java.time.ZoneId.systemDefault()
        val before = ZonedDateTime.of(2026, 12, 3, 8, 30, 0, 0, zone).toInstant().toEpochMilli()
        val after = ZonedDateTime.of(2026, 12, 3, 9, 30, 0, 0, zone).toInstant().toEpochMilli()
        val todayAtNine = ZonedDateTime.of(2026, 12, 3, 9, 0, 0, 0, zone)
        assertEquals(todayAtNine.toInstant().toEpochMilli(), RidgeLightPlan.from(emptyMap(), before).startUtc)
        assertEquals(todayAtNine.plusDays(1).toInstant().toEpochMilli(), RidgeLightPlan.from(emptyMap(), after).startUtc)
    }

    private val june = start("2026-06-21T11:00:00+02:00")

    private suspend fun duration(plan: Map<String, String>): Double {
        result(straightTrail(), plan, FakeHost())
        return assertNotNull(plugin.state.value).result.duration
    }

    @Test
    fun breaksLengthenTheHike() = runTest {
        val walking = duration(june)
        val withBreak = duration(june + (RidgeLightPlan.BREAKS to "1500.0:30"))
        assertEquals(walking + 1_800, withBreak, 1.0)
        assertEquals(1, plugin.state.value!!.result.breaks.size)
    }

    @Test
    fun breaksAtTheEndsOrBeyondAreDropped() = runTest {
        val walking = duration(june)
        assertEquals(walking, duration(june + (RidgeLightPlan.BREAKS to "0.0:30;2950.0:30;3950.0:20;20.0:10")), 1.0)
    }

    @Test
    fun cloudsColourTheStretches() = runTest {
        val host = FakeHost().apply { answer = { _, q -> forecast(q, cover = 100) } }
        val r = result(straightTrail(), june + (RidgeLightPlan.CLOUDS to "true"), host)
        assertEquals(listOf("clouded"), r.stretches.map { it.classId }.distinct(), "terrain sun under an overcast sky")
        val entry = r.legend.single()
        assertEquals("Behind clouds", entry.label)
        assertEquals(DataColour.CLOUDED, entry.colour)
        assertEquals(LinePattern.DASH_DOT_DOT, entry.pattern)
        assertIs<CloudStatus.Ready>(plugin.state.value!!.clouds)
    }

    @Test
    fun startTimesAndDaysFollowTheResult() = runTest {
        val host = FakeHost().apply { answer = { _, q -> forecast(q, cover = 0) } }
        result(straightTrail(), june + (RidgeLightPlan.CLOUDS to "true"), host)
        val state = assertNotNull(plugin.state.value)
        val sweep = assertNotNull(state.sweep)
        assertTrue(sweep.size > 20, "from before sunrise to before sunset: ${sweep.size}")
        assertTrue(sweep.zipWithNext().all { (a, b) -> b.departureUtc - a.departureUtc == 1_800_000L })
        assertTrue(sweep.all { it.skyTotals != null }, "the forecast covers the day")
        val days = assertNotNull(state.days)
        assertEquals(16, days.size, "today and the 15 days after it")
        assertTrue(days.zipWithNext().all { (a, b) -> b.dayUtcNoon - a.dayUtcNoon in 82_800_000L..90_000_000L })
        assertTrue(days.all { it.combined.getValue(SkyLight.SUN) > 0 })
    }

    @Test
    fun aForecastThatMissesTheHikeLeavesTheTerrainAlone() = runTest {
        // Only this morning's hours: neither the planned day nor any day at 11:00.
        val host = FakeHost().apply { answer = { _, q -> forecast(q, cover = 100, firstHours = 6) } }
        val r = result(straightTrail(), june + (RidgeLightPlan.CLOUDS to "true"), host)
        assertEquals(listOf("sun"), r.stretches.map { it.classId }.distinct())
        val state = assertNotNull(plugin.state.value)
        assertEquals(CloudStatus.NotForDate, state.clouds)
        assertEquals(null, state.sky)
        assertEquals(emptyList(), state.days, "no day to compare")
    }

    @Test
    fun anotherTrailClearsTheState() = runTest {
        result(straightTrail(), june, FakeHost())
        assertNotNull(plugin.state.value)
        val short = TrailSnapshot("t2", "Short", listOf(SnapshotPoint(0.0, 46.6, 7.9, 1_000.0, 0)), 1.0)
        analysis.analyse(short, june, FakeHost()).toList()
        assertEquals(null, plugin.state.value)
    }

    @Test
    fun germanTexts() = runTest {
        val r = result(straightTrail(), start("2026-06-21T11:00:00+02:00"), FakeHost(language = "de"))
        assertEquals("Sonne", r.legend.single().label)
        assertTrue(r.summary.first().value.endsWith("(100\u00A0%)"), r.summary.toString())
    }

    /** Open-Meteo's answer for the request's days, [cover] % cloud every hour; with [firstHours], only those hours of the first day. */
    private fun forecast(query: Map<String, String>, cover: Int, firstHours: Int? = null): ConnectorResult {
        val places = query.getValue("latitude").split(',').size
        val first = java.time.LocalDate.parse(query.getValue("start_date")).atStartOfDay(java.time.ZoneOffset.UTC).toEpochSecond()
        val last = java.time.LocalDate.parse(query.getValue("end_date")).atStartOfDay(java.time.ZoneOffset.UTC).toEpochSecond()
        val hours = firstHours ?: ((last - first) / 3_600 + 24).toInt()
        val times = (0 until hours).map { first + it * 3_600L }
        val time = times.joinToString(",") { "$it.0" }
        val cloudCover = times.joinToString(",") { "$cover.0" }
        val one = """{"hourly":{"time":[$time],"cloud_cover":[$cloudCover]}}"""
        return ConnectorResult.Ok(List(places) { one }.joinToString(",", "[", "]"))
    }

    private companion object {
        val NOW = ZonedDateTime.parse("2026-06-20T18:00:00+02:00").toInstant().toEpochMilli()
    }
}
