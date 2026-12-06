@file:OptIn(ExperimentalTrailAnalysis::class, ExperimentalTestApi::class)

package net.fernweh.plugins.ridgelight.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import net.fernweh.plugin.api.ExperimentalTrailAnalysis
import net.fernweh.plugins.ridgelight.FakeHost
import net.fernweh.plugins.ridgelight.RidgeLightPlan
import net.fernweh.plugins.ridgelight.RidgeLightPlugin
import net.fernweh.plugins.ridgelight.straightTrail
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class SunProfileTest {
    private val now = ZonedDateTime.parse("2026-06-20T18:00:00+02:00").toInstant().toEpochMilli()
    private val plugin = RidgeLightPlugin { now }

    @Test
    fun theProfileKeepsItsHeightWhileTheCursorMovesOntoABreakOrNearAnEnd() = steadyHeight(fontScale = 1f)

    @Test
    fun withLargeTextToo() = steadyHeight(fontScale = 2f)

    private fun steadyHeight(fontScale: Float) = runComposeUiTest {
        val start = ZonedDateTime.parse("2026-06-21T11:00:00+02:00").toInstant().toEpochMilli()
        val plan = mapOf(RidgeLightPlan.START to start.toString(), RidgeLightPlan.BREAKS to "700.0:30")
        val state = runBlocking {
            plugin.trailAnalysis().analyse(straightTrail(), plan, FakeHost()).toList()
            assertNotNull(plugin.state.value)
        }
        val stop = state.result.breaks.single().stop
        val atBreak = trailMAtSeconds(state, (stop.startSeconds + stop.endSeconds) / 2)
        val nearEnd = state.distances.trailEnd - END_MARGIN_M / 2
        var cursor by mutableStateOf<Double?>(300.0)
        var height = 0
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) { MaterialTheme {
                // Narrow, so the reading's lines wrap.
                Box(Modifier.width(240.dp).onSizeChanged { height = it.height }) {
                    SunProfile(state, rememberSectionWords(), cursor, {}, PlanActions(state.plan, { now }, {}, { _, _ -> }))
                }
            } }
        }
        waitForIdle()
        val walking = height
        cursor = atBreak
        waitForIdle()
        assertEquals(walking, height, "the sheet's half height follows this part: locking onto a break must not move it")
        cursor = nearEnd
        waitForIdle()
        assertEquals(walking, height, "near an end, where no break can be added")
        // Every step of the hike, at its start and middle.
        val s = state.result.schedule
        for (i in s.stepStart.indices) {
            for (t in listOf(s.stepStart[i], s.stepStart[i] + s.stepSpan[i] / 2)) {
                cursor = trailMAtSeconds(state, t)
                waitForIdle()
                assertEquals(walking, height, "at $t s")
            }
        }
    }
}
