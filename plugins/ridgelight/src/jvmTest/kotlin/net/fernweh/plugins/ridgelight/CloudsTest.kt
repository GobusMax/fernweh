@file:OptIn(ExperimentalTrailAnalysis::class)

package net.fernweh.plugins.ridgelight

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import net.fernweh.plugin.api.AnalysisEvent
import net.fernweh.plugin.api.AnalysisResult
import net.fernweh.plugin.api.ConnectorResult
import net.fernweh.plugin.api.ExperimentalTrailAnalysis
import net.fernweh.plugin.api.TrailSnapshot
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CloudsTest {
    private var now = ZonedDateTime.parse("2026-06-20T18:00:00+02:00").toInstant().toEpochMilli()
    private val plugin = RidgeLightPlugin { now }
    private val analysis = plugin.trailAnalysis()
    private val start = ZonedDateTime.parse("2026-06-21T11:00:00+02:00").toInstant().toEpochMilli()
    private val withClouds = mapOf(RidgeLightPlan.START to start.toString(), RidgeLightPlan.CLOUDS to "true")
    private val locale = Locale.getDefault()

    @BeforeTest
    fun ukTimes() = Locale.setDefault(Locale.UK)

    @AfterTest
    fun restore() = Locale.setDefault(locale)

    /** Overcast everywhere, every hour of the day, for as many places as the request names. */
    private fun overcast(query: Map<String, String>, cover: Int = 100): ConnectorResult {
        val places = query.getValue("latitude").split(',').size
        val day = start / 1000 / 86_400 * 86_400
        val hours = (0 until 48).map { day + it * 3_600L }
        val times = hours.joinToString(",") { "$it.0" }
        val one = """{"hourly":{"time":[$times],"cloud_cover":[${hours.joinToString(",") { "$cover.0" }}]}}"""
        return ConnectorResult.Ok(List(places) { one }.joinToString(",", "[", "]"))
    }

    private suspend fun run(trail: TrailSnapshot, plan: Map<String, String>, host: FakeHost): AnalysisResult {
        val events = analysis.analyse(trail, plan, host).toList()
        return assertIs<AnalysisEvent.Done>(events.last(), "$events").result
    }

    private fun AnalysisResult.input(label: String) = inputs.single { it.label == label }.value

    @Test
    fun oneRequestCoversTheWholeForecast() = runTest {
        val host = FakeHost().apply { answer = { _, q -> overcast(q) } }
        run(straightTrail(points = 300), withClouds, host) // 15 km
        val (path, query) = host.requests.single()
        assertEquals("/v1/forecast", path)
        val lats = query.getValue("latitude").split(',').map { it.toDouble() }
        val lons = query.getValue("longitude").split(',').map { it.toDouble() }
        assertEquals(6, lats.size)
        for (v in lats + lons) assertEquals(Math.round(v * 100) / 100.0, v, 1e-9, "$v is rounded to 0.01°")
        assertEquals("2026-06-20", query["start_date"], "today (UTC)")
        assertEquals("2026-07-05", query["end_date"], "and the 15 days after it")
    }

    @Test
    fun cloudsAddTheSkyToTheSummary() = runTest {
        val host = FakeHost().apply { answer = { _, q -> overcast(q) } }
        val r = run(straightTrail(), withClouds, host)
        assertEquals(listOf("clouded"), r.stretches.map { it.classId }.distinct())
        val behind = r.summary.single { it.label == "Behind clouds" }
        assertTrue(behind.value.endsWith("(100%)"), behind.value)
        assertTrue(r.input("Clouds").startsWith("Open-Meteo.com forecast from 18:00"), r.input("Clouds"))
        assertTrue(r.accessibleSummary.contains("sun behind clouds for"), r.accessibleSummary)
    }

    @Test
    fun forecastIsCachedThreeHours() = runTest {
        val host = FakeHost().apply { answer = { _, q -> overcast(q) } }
        run(straightTrail(), withClouds, host)
        now += 2 * 3_600_000L
        run(straightTrail(), withClouds, host)
        assertEquals(1, host.requests.size, "within three hours: from the cache")
        now += 3_600_000L + 1
        run(straightTrail(), withClouds, host)
        assertEquals(2, host.requests.size, "older: asked again")
    }

    @Test
    fun cloudsNeedConsent() = runTest {
        val host = FakeHost().apply { answer = { _, _ -> ConnectorResult.NoConsent } }
        val r = run(straightTrail(), withClouds, host)
        assertTrue(r.summary.none { it.label.contains("clouds") }, r.summary.toString())
        assertEquals("not included: Open-Meteo isn’t allowed", r.input("Clouds"))
    }

    @Test
    fun offlineKeepsTheTerrainResult() = runTest {
        val host = FakeHost().apply { answer = { _, _ -> ConnectorResult.Offline } }
        val r = run(straightTrail(), withClouds, host)
        assertEquals(listOf("sun"), r.stretches.map { it.classId }.distinct())
        assertEquals("not loaded: no connection, or working offline", r.input("Clouds"))
    }

    @Test
    fun noRequestWithoutClouds() = runTest {
        val host = FakeHost().apply { answer = { _, q -> overcast(q) } }
        val r = run(straightTrail(), mapOf(RidgeLightPlan.START to start.toString()), host)
        assertEquals(emptyList(), host.requests)
        assertEquals("not included", r.input("Clouds"))
    }

    @Test
    fun beyondTheForecastTheTerrainAloneCounts() = runTest {
        val host = FakeHost().apply { answer = { _, q -> overcast(q) } }
        val later = mapOf(RidgeLightPlan.START to (start + 30L * 86_400_000).toString(), RidgeLightPlan.CLOUDS to "true")
        val r = run(straightTrail(), later, host)
        assertEquals(1, host.requests.size, "the forecast still compares the days it has")
        assertEquals(listOf("sun"), r.stretches.map { it.classId }.distinct())
        assertEquals("no forecast for this date yet", r.input("Clouds"))
        assertEquals(CloudStatus.NotForDate, plugin.state.value!!.clouds)
    }

    @Test
    fun forecastAfterSkipsTheCache() = runTest {
        val host = FakeHost().apply { answer = { _, q -> overcast(q) } }
        run(straightTrail(), withClouds, host)
        now += 60_000
        val refresh = withClouds + (RidgeLightPlan.FORECAST_AFTER to now.toString())
        run(straightTrail(), refresh, host)
        assertEquals(2, host.requests.size, "Refresh asks again")
        run(straightTrail(), refresh, host)
        assertEquals(2, host.requests.size, "the new forecast is kept")
        assertEquals(CloudStatus.Ready(now), plugin.state.value!!.clouds)
    }

    @Test
    fun aFailedRefreshKeepsTheForecast() = runTest {
        val host = FakeHost().apply { answer = { _, q -> overcast(q) } }
        run(straightTrail(), withClouds, host)
        val fetched = now
        now += 60_000
        host.answer = { _, _ -> ConnectorResult.Offline }
        val r = run(straightTrail(), withClouds + (RidgeLightPlan.FORECAST_AFTER to now.toString()), host)
        assertEquals(listOf("clouded"), r.stretches.map { it.classId }.distinct())
        assertEquals(CloudStatus.Ready(fetched), plugin.state.value!!.clouds)
    }

    @Test
    fun aClearSkyRepeatsNothing() = runTest {
        val host = FakeHost().apply { answer = { _, q -> overcast(q, cover = 0) } }
        val r = run(straightTrail(), withClouds, host)
        assertEquals(listOf("Sun"), r.summary.map { it.label }, "the sun row already says it")
        assertEquals("Open-Meteo.com forecast from 18:00 (CC BY 4.0)", r.input("Clouds"))
        assertTrue(!r.accessibleSummary.contains("cloud"), r.accessibleSummary)
    }
}
