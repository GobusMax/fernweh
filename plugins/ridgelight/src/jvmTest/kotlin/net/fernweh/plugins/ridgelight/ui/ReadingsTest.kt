@file:OptIn(ExperimentalTrailAnalysis::class)

package net.fernweh.plugins.ridgelight.ui

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import net.fernweh.plugin.api.ExperimentalTrailAnalysis
import net.fernweh.plugins.ridgelight.DayEntry
import net.fernweh.plugins.ridgelight.FakeHost
import net.fernweh.plugins.ridgelight.RidgeLightPlan
import net.fernweh.plugins.ridgelight.RidgeLightPlugin
import net.fernweh.plugins.ridgelight.RidgeLightState
import net.fernweh.plugins.ridgelight.straightTrail
import net.fernweh.designsystem.DataPattern
import net.fernweh.plugins.ridgelight.resources.*
import net.ridgelight.core.analysis.Light
import net.ridgelight.core.analysis.SweepEntry
import net.ridgelight.core.weather.SkyLight
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ReadingsTest {
    private val plugin = RidgeLightPlugin { ZonedDateTime.parse("2026-06-20T18:00:00+02:00").toInstant().toEpochMilli() }

    private suspend fun stateFor(
        trail: net.fernweh.plugin.api.TrailSnapshot,
        iso: String,
        host: FakeHost = FakeHost(),
        breaks: String? = null,
    ): RidgeLightState {
        val start = ZonedDateTime.parse(iso).toInstant().toEpochMilli()
        val plan = mapOf(RidgeLightPlan.START to start.toString()) + listOfNotNull(breaks?.let { RidgeLightPlan.BREAKS to it })
        plugin.trailAnalysis().analyse(trail, plan, host).toList()
        return assertNotNull(plugin.state.value)
    }

    @Test
    fun cursorRoundTripsThroughTime() = runTest {
        // Two parts 1 km apart: 0–1,450 m and 1,450–2,900 m along the trail.
        val state = stateFor(straightTrail(parts = 2, gapM = 1_000.0), "2026-06-21T11:00:00+02:00")
        for (m in listOf(0.0, 100.0, 700.0, 1_400.0, 1_449.0, 1_450.0, 1_451.0, 1_500.0, 2_200.0, 2_900.0)) {
            assertEquals(m, trailMAtSeconds(state, secondsAtTrailM(state, m)), 1.0, "at $m m")
        }
        assertTrue(secondsAtTrailM(state, 1_451.0) > secondsAtTrailM(state, 1_449.0), "time goes on across the gap")
    }

    @Test
    fun atABreakTheCursorIsTheBreak() = runTest {
        val state = stateFor(straightTrail(), "2026-06-21T11:00:00+02:00", breaks = "700.0:30")
        val stop = state.result.breaks.single().stop
        assertEquals(stop.startSeconds, secondsAtTrailM(state, 700.0), 1.0, "the cursor at the break shows the break")
        assertEquals(700.0, trailMAtSeconds(state, stop.startSeconds + 600), 1.0, "during the break the hiker stays put")
        assertTrue(secondsAtTrailM(state, 760.0) > stop.endSeconds, "past it, after the break")
    }

    @Test
    fun theBreaksListFindsAPlannedBreakBetweenNodes() = runTest {
        // The Breaks dialog names each planned break's time from the engine's break, held at a node.
        val state = stateFor(straightTrail(), "2026-06-21T11:00:00+02:00", breaks = "712.0:30")
        assertEquals(state.result.breaks.single(), breakAtTrailM(state, 712.0))
        assertEquals(null, breakAtTrailM(state, 300.0))
    }

    @Test
    fun aBreakBetweenNodesIsFoundWhereItWasPlanned() = runTest {
        // The engine stops at the route node nearest to the plan; "Break here" leaves the cursor at the plan's place.
        val state = stateFor(straightTrail(), "2026-06-21T11:00:00+02:00", breaks = "712.0:30")
        val stop = state.result.breaks.single().stop
        assertEquals(stop.startSeconds, secondsAtTrailM(state, 712.0), 1.0)
    }

    /** Each template as "name(arguments)", so tests see which text was put together from what. */
    private val testWords = SectionWords(
        "en",
        listOf(
            Res.string.readout_break, Res.string.readout_break_spoken, Res.string.readout_place, Res.string.readout_sun_up,
            Res.string.km, Res.string.metres, Res.string.sky_clear, Res.string.light_in_fog, Res.string.light_above_clouds,
        ).associateWith { r -> "${r.key}(" + (1..3).joinToString(",") { "%$it\$s" } + ")" },
    )

    @Test
    fun theReadingsRoomCoversEveryMomentOfTheHike() = runTest {
        val state = stateFor(straightTrail(), "2026-06-21T11:00:00+02:00", breaks = "700.0:30")
        val room = readoutRoom(state, testWords)
        val s = state.result.schedule
        val moments = s.stepStart.indices.flatMap { listOf(s.stepStart[it], s.stepStart[it] + s.stepSpan[it] / 2) } + state.result.duration
        val longestTitle = room.titles.maxOf { it.length }
        val longestDetail = room.details.maxOf { it.length }
        for (t in moments) {
            val r = readoutAt(state, t, testWords)
            if (r.atBreak) {
                assertTrue(r.title in room.titles && r.detail in room.details, "the break's own reading is held: $r")
            } else {
                assertTrue(r.title.length <= longestTitle, "title at $t s: ${r.title} vs ${room.titles}")
                assertTrue(r.detail.length <= longestDetail, "detail at $t s: ${r.detail} vs ${room.details}")
            }
        }
    }

    @Test
    fun theReadoutSaysWhereAndInWhatLight() = runTest {
        // Two parts 1 km apart: the readout counts the trail's own distances.
        val state = stateFor(straightTrail(parts = 2, gapM = 1_000.0), "2026-06-21T11:00:00+02:00")
        val walking = readoutAt(state, secondsAtTrailM(state, 2_000.0), testWords)
        assertTrue(!walking.atBreak)
        assertEquals(2_000.0, walking.trailM, 1.0)
        assertTrue(walking.title.startsWith("readout_place("), walking.title)
        assertTrue("km(2.0" in walking.title, walking.title)
        assertEquals(SkyLight.SUN, walking.light)
    }

    @Test
    fun theReadoutAtABreakNamesTheBreak() = runTest {
        val state = stateFor(straightTrail(), "2026-06-21T11:00:00+02:00", breaks = "700.0:30")
        val stop = state.result.breaks.single().stop
        val r = readoutAt(state, stop.startSeconds + 60, testWords)
        assertTrue(r.atBreak)
        assertTrue(r.title.startsWith("readout_break("), r.title)
        assertTrue("km(0.7" in r.title, r.title)
        assertTrue("30 min" in r.detail || "30\u00A0min" in r.detail, r.detail)
    }

    @Test
    fun bestStartNeedsAMinuteOfSun() {
        fun entry(t: Long, sun: Double, partly: Double = 0.0) = SweepEntry(
            t, mapOf(Light.SUN to sun + partly), 3_600.0,
            SkyLight.entries.associateWith { 0.0 } + mapOf(SkyLight.SUN to sun, SkyLight.SUN_AND_CLOUDS to partly),
        )
        assertNull(bestStart(listOf(entry(1, 59.0), entry(2, 0.0))))
        assertNull(bestStart(emptyList()))
        val best = entry(3, 30.0, partly = 100.0) // 30 s + half of 100 s
        assertSame(best, bestStart(listOf(entry(1, 59.0), best, entry(2, 20.0))))
    }

    @Test
    fun bestDayNeedsTenMinutesOfSun() {
        fun day(noon: Long, sun: Double) = DayEntry(noon, SkyLight.entries.associateWith { 0.0 } + (SkyLight.SUN to sun), 3_600.0)
        assertNull(bestDay(listOf(day(1, 599.0), day(2, 10.0))))
        val best = day(3, 601.0)
        assertSame(best, bestDay(listOf(day(1, 599.0), best)))
    }

    @Test
    fun lightChangesFindEachChange() = runTest {
        // A wall south of the trail's eastern half: sun, then shade at midday in December.
        val host = FakeHost(height = { lat, lon -> if (lat < 46.59 && lon > 7.92) 4_000.0 else 1_000.0 })
        val state = stateFor(straightTrail(), "2026-12-21T12:00:00+01:00", host)
        val changes = lightChanges(state.result, null)
        val runs = state.result.runs.filter { it.breakIndex == null }
        assertTrue(runs.size > 1, "the test needs a change of light: ${runs.map { it.light }}")
        assertEquals(runs.drop(1).map { it.startSeconds }, changes)
    }

    @Test
    fun eachLightHasItsDataClass() {
        assertEquals(SkyLight.entries.size, SkyLight.entries.map { it.dataClass() }.toSet().size)
    }

    @Test
    fun eachLightHasThePatternItDeclares() {
        assertEquals(SkyLight.entries.size, SkyLight.entries.map { it.dataPattern() }.toSet().size)
        assertEquals(DataPattern.SOLID, SkyLight.SUN.dataPattern())
        assertEquals(DataPattern.DASHED, SkyLight.SHADE.dataPattern())
    }

    @Test
    fun runsSplitWhereTheLightChangesOrAHeightIsMissing() {
        val sun = SkyLight.SUN
        val shade = SkyLight.SHADE
        val lights = listOf(sun, sun, shade, shade, shade, sun)
        assertEquals(listOf(0..1, 2..4, 5..5), runsOf(lights, lights.map { true }))
        assertEquals(listOf(0..1, 2..2, 4..4, 5..5), runsOf(lights, listOf(true, true, true, false, true, true)))
        assertEquals(emptyList(), runsOf(emptyList(), emptyList()))
    }

    @Test
    fun templatesAreFilledInOrder() {
        assertEquals("Pause 9:00–9:30 · km\u00A04,2", fill("Pause %1\$s–%2\$s · %3\$s", arrayOf("9:00", "9:30", "km\u00A04,2")))
        assertEquals("1200\u00A0m", fill("%1\$d\u00A0m", arrayOf(1200)))
        assertEquals("no sun", fill("no sun", emptyArray()))
    }

    @Test
    fun kilometresInEachLanguage() {
        val en = SectionWords("en", emptyMap())
        val de = SectionWords("de", emptyMap())
        assertEquals("4.2", en.kmNumber(4_249.0))
        assertEquals("4,3", de.kmNumber(4_251.0))
        assertEquals("0.0", en.kmNumber(0.0))
        assertEquals("12.0", en.kmNumber(11_980.0))
    }
}
