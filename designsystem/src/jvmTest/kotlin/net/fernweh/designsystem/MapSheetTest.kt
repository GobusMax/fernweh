package net.fernweh.designsystem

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

    @androidx.compose.runtime.Composable
    private fun Sheet(state: MapSheetState) = MaterialTheme {
        Box(Modifier.size(400.dp, 600.dp)) {
            MapSheet(state, peekHeight = 96.dp, handleLabel = "Sheet", expandLabel = "Expand", collapseLabel = "Collapse") {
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
}
