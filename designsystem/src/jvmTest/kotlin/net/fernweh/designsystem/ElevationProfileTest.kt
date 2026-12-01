package net.fernweh.designsystem

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ElevationProfileTest {
    private val series = ProfileSeries(
        distancesM = doubleArrayOf(0.0, 1000.0, 2000.0, 3000.0),
        elevationsM = doubleArrayOf(500.0, 500.0, 600.0, 500.0),
        partStarts = intArrayOf(0),
        sectionStartsM = doubleArrayOf(0.0, 1000.0, 2000.0),
    )

    @Test
    fun setProgressMovesTheCursor() = runComposeUiTest {
        var cursor: Double? = null
        setContent { Profile(cursorM = 10.0) { cursor = it } }
        onNodeWithTag(TAG).performSemanticsAction(SemanticsActions.SetProgress) { it(500f) }
        assertEquals(500.0, cursor!!, 1e-6)
    }

    @Test
    fun nextSectionActionJumps() = runComposeUiTest {
        var cursor: Double? = null
        setContent { Profile(cursorM = 10.0) { cursor = it } }
        val actions = onNodeWithTag(TAG).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        actions.single { it.label == "Next section" }.action()
        assertEquals(1000.0, cursor!!, 1e-6)
    }

    @Test
    fun descriptionFollowsCursor() = runComposeUiTest {
        setContent { Profile(cursorM = 1500.0) {} }
        onNodeWithTag(TAG).assertContentDescriptionEquals("at 1500 m")
        val range = onNodeWithTag(TAG).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(1500f, range.current, 1e-3f)
        assertEquals(3000f, range.range.endInclusive, 1e-3f)
    }

    @Test
    fun infoButtonOpensItsText() = runComposeUiTest {
        setContent { MaterialTheme { InfoButton("Ascent", "Smoothed at 5 m.", "About ascent", "OK") } }
        onNodeWithContentDescription("About ascent").performClick()
        onNodeWithText("Smoothed at 5 m.").assertExists()
        onNodeWithText("OK").performClick()
        onNodeWithText("Smoothed at 5 m.").assertDoesNotExist()
    }

    @androidx.compose.runtime.Composable
    private fun Profile(cursorM: Double?, onCursor: (Double) -> Unit) = MaterialTheme {
        ElevationProfile(
            series = series,
            cursorM = cursorM,
            onCursor = onCursor,
            describe = { "at ${it.toInt()} m" },
            nextSectionLabel = "Next section",
            previousSectionLabel = "Previous section",
            modifier = Modifier.size(300.dp, 120.dp).testTag(TAG),
        )
    }

    private companion object {
        const val TAG = "profile"
    }

    @Test
    fun highestAndLowestPointLabelTheProfile() = runComposeUiTest {
        setContent {
            MaterialTheme {
                ElevationProfile(
                    series = series,
                    cursorM = null,
                    onCursor = {},
                    describe = { "" },
                    nextSectionLabel = "Next section",
                    previousSectionLabel = "Previous section",
                    highest = "600 m",
                    lowest = "500 m",
                    rangeDescription = "From 500 m to 600 m",
                    modifier = Modifier.size(300.dp, 120.dp),
                )
            }
        }
        onNodeWithContentDescription("From 500 m to 600 m").assertExists()
    }

    @Test
    fun steepProfileFillsTheChart() {
        val scale = ProfileScale.of(doubleArrayOf(500.0, 600.0, 550.0), heightPx = 120f, padPx = 4f)!!
        assertEquals(4f, scale.y(600.0), 0.01f)
        assertEquals(116f, scale.y(500.0), 0.01f)
    }

    @Test
    fun flatProfileIsCentredSoItsLabelsMeetTheLine() {
        val scale = ProfileScale.of(doubleArrayOf(412.0, 416.0, Double.NaN), heightPx = 120f, padPx = 4f)!!
        assertEquals(120f - scale.y(412.0), scale.y(416.0), 0.01f, "4 m in a 10 m span sits in the middle")
        kotlin.test.assertTrue(scale.y(416.0) > 4f, "a flat line isn't stretched to the top")
    }

    @Test
    fun cursorLabelCentresOnTheCursorAndStaysInside() {
        assertEquals(100f, cursorLabelX(fraction = 0.5, chartWidth = 300f, labelWidth = 100f), 0.01f)
        assertEquals(0f, cursorLabelX(fraction = 0.05, chartWidth = 300f, labelWidth = 100f), 0.01f)
        assertEquals(200f, cursorLabelX(fraction = 1.0, chartWidth = 300f, labelWidth = 100f), 0.01f)
    }

    @Test
    fun cursorLabelShowsOnlyWithACursor() = runComposeUiTest {
        var cursor by androidx.compose.runtime.mutableStateOf<Double?>(null)
        setContent {
            MaterialTheme {
                ElevationProfile(
                    series = series,
                    cursorM = cursor,
                    onCursor = {},
                    describe = { "" },
                    nextSectionLabel = "Next section",
                    previousSectionLabel = "Previous section",
                    cursorLabel = cursor?.let { "${it.toInt()} m along" },
                    modifier = Modifier.size(300.dp, 140.dp),
                )
            }
        }
        onNodeWithTag(CURSOR_LABEL_TAG).assertDoesNotExist()
        cursor = 1500.0
        onNodeWithTag(CURSOR_LABEL_TAG).assertExists()
    }

    @Test
    fun cursorLabelIsNotCutOffAtLargeText() = runComposeUiTest {
        setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, fontScale = 2f),
            ) {
                MaterialTheme {
                    ElevationProfile(
                        series = series,
                        cursorM = 1500.0,
                        onCursor = {},
                        describe = { "" },
                        nextSectionLabel = "Next section",
                        previousSectionLabel = "Previous section",
                        cursorLabel = "1.5 km, 550 m",
                        modifier = Modifier.width(300.dp),
                    )
                }
            }
        }
        val label = onNodeWithTag(CURSOR_LABEL_TAG).fetchSemanticsNode()
        val lineHeight = with(label.layoutInfo.density) { 20.sp.toPx() } // labelLarge's line height at this scale
        kotlin.test.assertTrue(label.size.height >= lineHeight - 1, "label ${label.size.height} px tall, its line needs $lineHeight px")
    }
}
