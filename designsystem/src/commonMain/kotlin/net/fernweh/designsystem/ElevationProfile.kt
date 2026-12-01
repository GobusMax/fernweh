package net.fernweh.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp

/**
 * The elevation profile with a cursor, and the [highest] and [lowest] point as labels at its top
 * and bottom ([rangeDescription] says them to screen readers). Tapping or dragging sideways moves
 * the cursor (vertical drags are left to the sheet around it). For screen readers the chart is one
 * adjustable element: swiping up or down moves the cursor by 1 % of the trail, custom actions jump
 * to the next or previous section, and [describe] says where the cursor is.
 */
@Composable
@Suppress("LongParameterList")
fun ElevationProfile(
    series: ProfileSeries,
    cursorM: Double?,
    onCursor: (Double) -> Unit,
    describe: (Double) -> String,
    nextSectionLabel: String,
    previousSectionLabel: String,
    modifier: Modifier = Modifier,
    highest: String? = null,
    lowest: String? = null,
    rangeDescription: String? = null,
) {
    val length = series.lengthM
    val onCursorNow = rememberUpdatedState(onCursor)
    val at = cursorM ?: 0.0
    val line = MaterialTheme.colorScheme.primary
    val cursorColour = MaterialTheme.colorScheme.onSurface
    Row(modifier.profileSemantics(series, at, describe(at), nextSectionLabel, previousSectionLabel) { onCursorNow.value(it) }) {
        if (highest != null && lowest != null) {
            Column(
                Modifier.fillMaxHeight().padding(end = 8.dp).clearAndSetSemantics { rangeDescription?.let { contentDescription = it } },
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                val style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                Text(highest, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(lowest, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Canvas(
            Modifier.weight(1f).fillMaxHeight()
                .pointerInput(series) {
                    detectTapGestures { onCursorNow.value(distanceAt(it.x, size.width.toFloat(), length)) }
                }
                .pointerInput(series) {
                    detectHorizontalDragGestures { change, _ ->
                        onCursorNow.value(distanceAt(change.position.x, size.width.toFloat(), length))
                    }
                },
        ) { drawProfile(series, cursorM, line, cursorColour) }
    }
}

/** One adjustable element: progress over the trail's length, and jumps between sections. */
private fun Modifier.profileSemantics(
    series: ProfileSeries,
    at: Double,
    description: String,
    nextSectionLabel: String,
    previousSectionLabel: String,
    onCursor: (Double) -> Unit,
): Modifier = semantics {
    val length = series.lengthM
    contentDescription = description
    progressBarRangeInfo = ProgressBarRangeInfo(at.toFloat(), 0f..length.toFloat(), steps = STEPS)
    setProgress { target ->
        onCursor(target.toDouble().coerceIn(0.0, length))
        true
    }
    customActions = listOf(
        CustomAccessibilityAction(nextSectionLabel) {
            series.sectionStartsM.firstOrNull { it > at + EPSILON_M }?.let { onCursor(it); true } ?: false
        },
        CustomAccessibilityAction(previousSectionLabel) {
            series.sectionStartsM.lastOrNull { it < at - EPSILON_M }?.let { onCursor(it); true } ?: false
        },
    )
}

/** The line per part (never across a gap or a point without elevation), and the cursor. */
private fun DrawScope.drawProfile(series: ProfileSeries, cursorM: Double?, line: Color, cursorColour: Color) {
    val length = series.lengthM
    val known = series.elevationsM.filter { !it.isNaN() }
    if (length <= 0 || known.isEmpty()) return
    val low = known.min()
    val span = (known.max() - low).coerceAtLeast(MIN_SPAN_M)
    val pad = 4.dp.toPx()
    fun x(d: Double) = (d / length * size.width).toFloat()
    fun y(e: Double) = (pad + (size.height - 2 * pad) * (1 - (e - low) / span)).toFloat()
    val path = Path()
    var drawing = false
    for (i in series.distancesM.indices) {
        val e = series.elevationsM[i]
        if (e.isNaN() || i in series.partStarts) drawing = false
        if (e.isNaN()) continue
        if (drawing) path.lineTo(x(series.distancesM[i]), y(e)) else path.moveTo(x(series.distancesM[i]), y(e))
        drawing = true
    }
    drawPath(path, line, style = Stroke(width = 2.dp.toPx()))
    if (cursorM != null) {
        val cx = x(cursorM)
        drawLine(cursorColour, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 1.5.dp.toPx())
    }
}

private fun distanceAt(x: Float, width: Float, length: Double): Double =
    if (width <= 0f) 0.0 else (x / width * length).coerceIn(0.0, length)

/** 99 steps between start and end: one swipe moves the cursor by 1 % of the trail. */
private const val STEPS = 99
private const val EPSILON_M = 0.5
private const val MIN_SPAN_M = 10.0
