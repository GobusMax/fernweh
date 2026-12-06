package net.fernweh.designsystem

import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class MapSheetTest {
    @Test
    fun stepDownGoesFullHalfPeekHidden() {
        assertEquals(SheetHeight.HALF, MapSheetState(SheetHeight.FULL).stepDown())
        assertEquals(SheetHeight.PEEK, MapSheetState(SheetHeight.HALF).stepDown())
        assertEquals(SheetHeight.HIDDEN, MapSheetState(SheetHeight.PEEK).stepDown())
        assertNull(MapSheetState(SheetHeight.HIDDEN).stepDown())
    }

    @Test
    fun handleActionsChangeHeight() = runComposeUiTest {
        val state = MapSheetState(SheetHeight.PEEK)
        setContent { Sheet(state) }
        val handle = onNodeWithContentDescription("Sheet")
        handle.fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == "Expand" }.action()
        waitForIdle()
        assertEquals(SheetHeight.HALF, state.current)
        handle.fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == "Collapse" }.action()
        waitForIdle()
        assertEquals(SheetHeight.PEEK, state.current)
    }

    @Test
    fun visibleHeightMatchesHalf() = runComposeUiTest {
        val state = MapSheetState(SheetHeight.HALF)
        setContent { Sheet(state) }
        waitForIdle()
        assertEquals(270f, state.visibleHeight.value, 1f) // 45 % of 600 dp
    }

    @Test
    fun stepDownKeepsTheHandleThenHides() {
        val kept = MapSheetState(SheetHeight.PEEK).apply { keepHandle = true }
        assertEquals(SheetHeight.HANDLE, kept.stepDown())
        assertEquals(SheetHeight.HIDDEN, MapSheetState(SheetHeight.HANDLE).apply { keepHandle = true }.stepDown())
        assertEquals(SheetHeight.PEEK, MapSheetState(SheetHeight.HANDLE).stepUp())
    }

    @Test
    fun withAHandleKeptDraggingDownStopsAtTheHandle() = runComposeUiTest {
        val state = MapSheetState(SheetHeight.PEEK)
        var hidden = 0
        setContent { Sheet(state, keepHandle = true, onHidden = { hidden++ }) }
        waitForIdle()
        onNodeWithText("Trail").performTouchInput { swipeDown(startY = top, endY = top + 590f) }
        waitForIdle()
        assertEquals(SheetHeight.HANDLE, state.current, "dragged all the way down, the handle stays")
        assertEquals(SHEET_HANDLE.value, state.visibleHeight.value, 1f)
        assertEquals(0, hidden, "the trail stays selected")
    }

    @Test
    fun tappingTheHandleOpensPeek() = runComposeUiTest {
        val state = MapSheetState(SheetHeight.HANDLE)
        setContent { Sheet(state, keepHandle = true) }
        waitForIdle()
        onNodeWithContentDescription("Sheet").performClick()
        waitForIdle()
        assertEquals(SheetHeight.PEEK, state.current)
    }

    @Test
    fun theHandleComesAndGoesWithWhatItIsKeptFor() = runComposeUiTest {
        val state = MapSheetState(SheetHeight.HIDDEN)
        var keep by androidx.compose.runtime.mutableStateOf(false)
        var hidden = 0
        setContent { Sheet(state, keepHandle = keep, onHidden = { hidden++ }) }
        waitForIdle()
        keep = true
        waitForIdle()
        assertEquals(SheetHeight.HANDLE, state.current, "hidden isn't a height while the handle is kept")
        keep = false
        waitForIdle()
        assertEquals(SheetHeight.HIDDEN, state.current)
        assertEquals(0, hidden, "the handle going with its trail isn't the user closing the sheet")
    }

    @Test
    fun theSheetIsNoTallerThanTheSpaceBelowTheStatusBar() {
        // At Full it starts below the status bar: as tall as the whole space, its end would be off screen.
        assertEquals(576f, sheetSurfaceHeight(container = 600f, topInset = 24f))
    }

    @androidx.compose.runtime.Composable
    private fun Sheet(
        state: MapSheetState,
        halfHeight: androidx.compose.ui.unit.Dp? = null,
        keepHandle: Boolean = false,
        onHidden: () -> Unit = {},
    ) = MaterialTheme {
        Box(Modifier.size(400.dp, 600.dp)) {
            MapSheet(
                state,
                peekHeight = 96.dp,
                handleLabel = "Sheet",
                expandLabel = "Expand",
                collapseLabel = "Collapse",
                halfHeight = halfHeight,
                keepHandle = keepHandle,
                onHidden = onHidden,
            ) {
                Text("Trail")
            }
        }
    }

    @Test
    fun halfIsNeverBelowAVeryTallPeek() = runComposeUiTest {
        val state = MapSheetState(SheetHeight.PEEK)
        lateinit var scope: kotlinx.coroutines.CoroutineScope
        setContent {
            scope = androidx.compose.runtime.rememberCoroutineScope()
            MaterialTheme {
                Box(Modifier.size(400.dp, 600.dp)) {
                    MapSheet(state, peekHeight = 400.dp, handleLabel = "Sheet", expandLabel = "Expand", collapseLabel = "Collapse") {
                        Text("T")
                    }
                }
            }
        }
        waitForIdle()
        val peek = state.visibleHeight.value
        assertEquals(400f, peek, 1f)
        scope.launch { state.show(SheetHeight.HALF) }
        waitForIdle()
        kotlin.test.assertTrue(state.visibleHeight.value > peek, "Half (${state.visibleHeight}) must show more than Peek ($peek)")
    }

    @Test
    fun tappingTheHandleCyclesThroughTheHeights() = runComposeUiTest {
        val state = MapSheetState(SheetHeight.PEEK)
        setContent { Sheet(state) }
        val handle = onNodeWithContentDescription("Sheet")
        handle.performClick()
        waitForIdle()
        assertEquals(SheetHeight.HALF, state.current)
        handle.performClick()
        waitForIdle()
        assertEquals(SheetHeight.FULL, state.current)
        handle.performClick()
        waitForIdle()
        assertEquals(SheetHeight.PEEK, state.current, "taps cycle, so every height is reachable without dragging")
    }

    @Test
    fun halfFitsItsContentUpToThreeQuarters() = runComposeUiTest {
        val state = MapSheetState(SheetHeight.HALF)
        var half by androidx.compose.runtime.mutableStateOf(300.dp)
        setContent { Sheet(state, halfHeight = half) }
        waitForIdle()
        assertEquals(300f, state.visibleHeight.value, 1f)
        half = 560.dp
        waitForIdle()
        assertEquals(450f, state.visibleHeight.value, 1f) // 75 % of 600 dp
    }

    @Test
    fun hidingIsReportedOnceButNotAtStart() = runComposeUiTest {
        val state = MapSheetState(SheetHeight.HIDDEN)
        var hidden = 0
        lateinit var scope: kotlinx.coroutines.CoroutineScope
        setContent {
            scope = androidx.compose.runtime.rememberCoroutineScope()
            Sheet(state, onHidden = { hidden++ })
        }
        waitForIdle()
        assertEquals(0, hidden, "a sheet that starts hidden wasn't closed by anyone")
        scope.launch { state.show(SheetHeight.PEEK) }
        waitForIdle()
        scope.launch { state.show(SheetHeight.HIDDEN) }
        waitForIdle()
        assertEquals(1, hidden)
    }

    @Test
    fun halfFromContentNeedsNoExtraGapAbovePeek() = runComposeUiTest {
        val state = MapSheetState(SheetHeight.HALF)
        setContent { Sheet(state, halfHeight = 140.dp) }
        waitForIdle()
        assertEquals(140f, state.visibleHeight.value, 1f, "the content's own height, not Peek + 120 dp")
    }

    @Test
    fun leavingFullShowsTheTopAgain() = runComposeUiTest {
        val state = MapSheetState(SheetHeight.FULL)
        setContent {
            MaterialTheme {
                Box(Modifier.size(400.dp, 600.dp)) {
                    MapSheet(state, peekHeight = 96.dp, handleLabel = "Sheet", expandLabel = "Expand", collapseLabel = "Collapse") {
                        Text("Top")
                        Spacer(Modifier.height(1500.dp))
                        Text("Bottom")
                    }
                }
            }
        }
        onNodeWithText("Bottom").performScrollTo()
        onNodeWithText("Top").assertIsNotDisplayed()
        onNodeWithContentDescription("Sheet").performClick()
        waitForIdle()
        onNodeWithText("Top").assertIsDisplayed()
    }
}
