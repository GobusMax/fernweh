@file:OptIn(ExperimentalTrailAnalysis::class, ExperimentalTestApi::class)

package net.fernweh.plugins.ridgelight.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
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

class CloudsRowTest {
    private val now = ZonedDateTime.parse("2026-06-20T18:00:00+02:00").toInstant().toEpochMilli()
    private val plugin = RidgeLightPlugin { now }

    @Test
    fun theLabelAndTheSwitchAreOneControl() = runComposeUiTest {
        val start = ZonedDateTime.parse("2026-06-21T09:00:00+02:00").toInstant().toEpochMilli()
        val state = runBlocking {
            plugin.trailAnalysis().analyse(straightTrail(), mapOf(RidgeLightPlan.START to start.toString()), FakeHost()).toList()
            assertNotNull(plugin.state.value)
        }
        var used: String? = null
        setContent {
            MaterialTheme {
                CloudsRow(state, rememberSectionWords(), PlanActions(state.plan, { now }, {}, { connector, _ -> used = connector }))
            }
        }
        // One switch for screen readers, named by its label.
        val isSwitch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
        onNode(hasText("Clouds") and isSwitch).assertIsOff()
        onNodeWithText("Clouds").performClick()
        assertEquals(RidgeLightPlugin.OPEN_METEO, used, "tapping the label switches Clouds on (through the host's consent)")
    }
}
