package net.fernweh.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** How far the map sheet is pulled up; HANDLE: only its handle shows (while it keeps one, see [MapSheet]). */
enum class SheetHeight { HIDDEN, HANDLE, PEEK, HALF, FULL }

/** The handle's height: all that shows at [SheetHeight.HANDLE], and what the sheet adds above its content. */
val SHEET_HANDLE: Dp = 48.dp

/**
 * State of a [MapSheet]: its height, and how much of the screen it covers ([visibleHeight]), so
 * the map can keep the selected trail and its controls clear of it.
 */
@Stable
class MapSheetState(initial: SheetHeight) {
    internal val drag = AnchoredDraggableState(initial)
    internal var containerPx by mutableFloatStateOf(0f)
    internal var density by mutableFloatStateOf(1f)

    /** Dragged down, the sheet stops at its handle instead of going away ([MapSheet]'s keepHandle). */
    internal var keepHandle by mutableStateOf(false)

    val current: SheetHeight get() = drag.currentValue

    /** The part of the screen the sheet covers now, following drags and animations. */
    val visibleHeight: Dp
        get() {
            val offset = drag.offset.takeIf { !it.isNaN() } ?: return 0.dp
            return ((containerPx - offset).coerceAtLeast(0f) / density).dp
        }

    suspend fun show(height: SheetHeight) = drag.animateTo(height)

    /**
     * One step down: Full → Half → Peek → (the handle, while it is kept) → Hidden; null when already
     * hidden (Back then leaves the screen).
     */
    fun stepDown(): SheetHeight? = when (current) {
        SheetHeight.FULL -> SheetHeight.HALF
        SheetHeight.HALF -> SheetHeight.PEEK
        SheetHeight.PEEK -> if (keepHandle) SheetHeight.HANDLE else SheetHeight.HIDDEN
        SheetHeight.HANDLE -> SheetHeight.HIDDEN
        SheetHeight.HIDDEN -> null
    }

    /** One step up, for the handle's tap and "expand" action. */
    fun stepUp(): SheetHeight? = when (current) {
        SheetHeight.HIDDEN -> null
        SheetHeight.HANDLE -> SheetHeight.PEEK
        SheetHeight.PEEK -> SheetHeight.HALF
        SheetHeight.HALF -> SheetHeight.FULL
        SheetHeight.FULL -> null
    }
}

@Composable
fun rememberMapSheetState(initial: SheetHeight = SheetHeight.HIDDEN): MapSheetState = remember { MapSheetState(initial) }

/**
 * One standard (non-modal) sheet over the map with three heights (docs/plans/m1-step4-design.md,
 * m1-step4-feedback-1.md): Peek shows [peekHeight]; Half shows [halfHeight] (what the content
 * needs, at most 75 % of the space; when not given, 45 % and at least 120 dp above Peek); Full all
 * of it below the status bar.
 *
 * - Dragging the sheet or flinging it moves between heights; below Peek it closes, and
 *   [onHidden] is called once it has settled there. With [keepHandle], it stops at its handle
 *   instead ([SheetHeight.HANDLE], [SHEET_HANDLE] tall); only [MapSheetState.show] hides it then.
 *   An inner vertical scroll at its top hands further downward drags to the sheet; upward drags
 *   lift the sheet first. Horizontal gestures (the profile's cursor) never move it.
 * - Tapping the handle cycles Peek → Half → Full → Peek (from the handle height: Peek), so every
 *   height is reachable without dragging; for screen readers the handle also has "expand" and
 *   "collapse" actions.
 * - The sheet scrolls its content at Full only; leaving Full shows the content's top again.
 */
@Composable
@Suppress("LongParameterList")
fun MapSheet(
    state: MapSheetState,
    peekHeight: Dp,
    handleLabel: String,
    expandLabel: String,
    collapseLabel: String,
    modifier: Modifier = Modifier,
    halfHeight: Dp? = null,
    keepHandle: Boolean = false,
    onHidden: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val topInset = WindowInsets.statusBars.getTop(density).toFloat()
    state.keepHandle = keepHandle
    ReportHidden(state, onHidden)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val container = constraints.maxHeight.toFloat()
        val peek = with(density) { peekHeight.toPx() }
        val gap = with(density) { HALF_ABOVE_PEEK.toPx() }
        val half = with(density) { halfHeight?.toPx() } ?: (container * HALF_FRACTION)
        val handle = with(density) { SHEET_HANDLE.toPx() }
        val anchors = remember(container, peek, topInset, gap, half, halfHeight == null, keepHandle) {
            val peekAt = (container - peek).coerceAtLeast(topInset)
            // Half shows what the content needs, within limits; without that measure, it stays
            // well above Peek, which grows with large text, so "expand" always shows more.
            val floor = peek + if (halfHeight == null) gap else with(density) { MIN_STEP.toPx() }
            val halfShown = maxOf(minOf(half, container * MAX_HALF_FRACTION), floor)
            val halfAt = (container - halfShown).coerceAtLeast(topInset)
            DraggableAnchors {
                // While the handle is kept, drags and flings can't go lower: no Hidden to settle at.
                if (keepHandle) SheetHeight.HANDLE at container - handle else SheetHeight.HIDDEN at container
                SheetHeight.PEEK at peekAt
                SheetHeight.HALF at halfAt
                SheetHeight.FULL at topInset
            }
        }
        remember(anchors) {
            state.containerPx = container
            state.density = density.density
            state.drag.updateAnchors(anchors, lowestSwapped(state.drag.targetValue, keepHandle))
        }
        val fling = AnchoredDraggableDefaults.flingBehavior(state.drag)
        val nested = remember(state) { SheetScrollConnection(state.drag) }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(with(density) { sheetSurfaceHeight(container, topInset).toDp() })
                .offset { IntOffset(0, state.drag.requireOffsetOrZero().roundToInt()) }
                .nestedScroll(nested)
                .anchoredDraggable(state.drag, Orientation.Vertical, flingBehavior = fling),
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            tonalElevation = 2.dp,
            shadowElevation = 6.dp,
        ) {
            Column(Modifier.fillMaxWidth()) {
                Handle(state, handleLabel, expandLabel, collapseLabel)
                // Only Full scrolls; below it the content shows its top again.
                val scroll = rememberScrollState()
                LaunchedEffect(state.current) { if (state.current != SheetHeight.FULL) scroll.animateScrollTo(0) }
                Column(
                    Modifier.fillMaxWidth().verticalScroll(scroll, enabled = state.current == SheetHeight.FULL).padding(bottom = 8.dp),
                    content = content,
                )
            }
        }
    }
}

/** The handle: a tap cycles Peek → Half → Full → Peek; screen readers get "expand" and "collapse". */
@Composable
private fun Handle(state: MapSheetState, handleLabel: String, expandLabel: String, collapseLabel: String) {
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .fillMaxWidth()
            .height(SHEET_HANDLE)
            .clickable(onClickLabel = if (state.current == SheetHeight.FULL) collapseLabel else expandLabel) {
                val target = if (state.current == SheetHeight.FULL) SheetHeight.PEEK else state.stepUp()
                target?.let { scope.launch { state.show(it) } }
            }
            .semantics {
                role = Role.Button
                contentDescription = handleLabel
                customActions = listOf(
                    CustomAccessibilityAction(expandLabel) {
                        state.stepUp()?.let { scope.launch { state.show(it) }; true } ?: false
                    },
                    CustomAccessibilityAction(collapseLabel) {
                        val lower = state.stepDown()?.takeIf { it != SheetHeight.HIDDEN }
                        lower?.let { scope.launch { state.show(it) }; true } ?: false
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(32.dp, 4.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(2.dp)),
        )
    }
}

private fun AnchoredDraggableState<SheetHeight>.requireOffsetOrZero(): Float = offset.takeIf { !it.isNaN() } ?: 0f

/**
 * Calls [onHidden] when the sheet has settled hidden after being shown (not when it starts hidden,
 * nor when it goes from its handle).
 */
@Composable
private fun ReportHidden(state: MapSheetState, onHidden: () -> Unit) {
    val callback = rememberUpdatedState(onHidden)
    LaunchedEffect(state) {
        var shown = false
        snapshotFlow { state.drag.settledValue }.collect { height ->
            when (height) {
                SheetHeight.HIDDEN -> {
                    if (shown) callback.value()
                    shown = false
                }
                // From the handle, the sheet only goes away with what it was kept for: no close to report.
                SheetHeight.HANDLE -> shown = false
                else -> shown = true
            }
        }
    }
}

/**
 * Lets the sheet take drags before or after the content scrolls: upward drags lift the sheet
 * until it is full; downward drags the content no longer uses lower it.
 */
private class SheetScrollConnection(private val drag: AnchoredDraggableState<SheetHeight>) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val dy = available.y
        return if (dy < 0 && source == NestedScrollSource.UserInput) Offset(0f, drag.dispatchRawDelta(dy)) else Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput) Offset(0f, drag.dispatchRawDelta(available.y)) else Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity {
        val top = drag.anchors.minPosition()
        return if (available.y < 0 && drag.offset > top) {
            settle(available.y)
            available
        } else {
            Velocity.Zero
        }
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        settle(available.y)
        return available
    }

    /** A fast fling goes to the next height in its direction; a slow release to the nearest. */
    private suspend fun settle(velocity: Float) {
        val offset = drag.offset.takeIf { !it.isNaN() } ?: return
        val positions = SheetHeight.entries.mapNotNull { h -> drag.anchors.positionOf(h).takeIf { !it.isNaN() }?.let { h to it } }
        val target = when {
            velocity < -FLING_VELOCITY -> positions.filter { it.second < offset }.maxByOrNull { it.second }
            velocity > FLING_VELOCITY -> positions.filter { it.second > offset }.minByOrNull { it.second }
            else -> null
        } ?: positions.minByOrNull { kotlin.math.abs(it.second - offset) }
        target?.let { drag.animateTo(it.first) }
    }
}

/** The lowest height is the handle while it is kept, hidden otherwise: one stands in for the other. */
private fun lowestSwapped(target: SheetHeight, keepHandle: Boolean): SheetHeight = when {
    keepHandle && target == SheetHeight.HIDDEN -> SheetHeight.HANDLE
    !keepHandle && target == SheetHeight.HANDLE -> SheetHeight.HIDDEN
    else -> target
}

/** Pixels per second above which a release counts as a fling. */
private const val FLING_VELOCITY = 600f

/**
 * The sheet's height: the space below the status bar. At Full it starts there, so a sheet as tall
 * as the whole [container] would end [topInset] below the screen, cutting off its last part.
 */
internal fun sheetSurfaceHeight(container: Float, topInset: Float): Float = container - topInset

private const val HALF_FRACTION = 0.45f
private const val MAX_HALF_FRACTION = 0.75f
private val HALF_ABOVE_PEEK = 120.dp
private val MIN_STEP = 24.dp
