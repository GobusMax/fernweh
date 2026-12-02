package net.fernweh.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The elevation profile with a cursor, and the [highest] and [lowest] point as labels beside the
 * line ([rangeDescription] says them to screen readers). Tapping or dragging sideways moves the
 * cursor (vertical drags are left to the sheet around it); [cursorLabel] (distance and elevation
 * there) shows above the chart at the cursor, in a row kept free for it so nothing moves when it
 * appears. For screen readers the chart is one adjustable element: swiping up or down moves the
 * cursor by 1 % of the trail, custom actions jump to the next or previous section, and [describe]
 * says where the cursor is. A [band] (classed stretches, such as sun and shade) is drawn under the
 * chart; [describe] should name the class at the cursor.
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
    cursorLabel: String? = null,
    chartHeight: Dp = CHART_HEIGHT,
    band: List<BandPiece> = emptyList(),
) {
    val length = series.lengthM
    val onCursorNow = rememberUpdatedState(onCursor)
    val at = cursorM ?: 0.0
    val line = MaterialTheme.colorScheme.primary
    val cursorColour = MaterialTheme.colorScheme.onSurface
    // The label row is as tall as its text at the user's font size, with or without a cursor.
    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
    val labelRow = maxOf(LABEL_ROW, with(LocalDensity.current) { labelStyle.lineHeight.toDp() })
    val bandHeight = if (band.isEmpty()) 0.dp else BAND_HEIGHT + BAND_GAP
    Row(
        modifier.height(chartHeight + labelRow + bandHeight)
            .profileSemantics(series, at, describe(at), nextSectionLabel, previousSectionLabel) { onCursorNow.value(it) },
    ) {
        if (highest != null && lowest != null) {
            RangeLabels(
                series, highest, lowest, rangeDescription,
                Modifier.fillMaxHeight().padding(top = labelRow, end = 8.dp, bottom = bandHeight),
            )
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            val fraction = if (cursorM == null || length <= 0) null else (cursorM / length).coerceIn(0.0, 1.0)
            CursorLabel(cursorLabel.takeIf { fraction != null }, fraction ?: 0.0, labelStyle, labelRow)
            Canvas(
                Modifier.weight(1f).fillMaxWidth()
                    .pointerInput(series) {
                        detectTapGestures { onCursorNow.value(distanceAt(it.x, size.width.toFloat(), length)) }
                    }
                    .pointerInput(series) {
                        detectHorizontalDragGestures { change, _ ->
                            onCursorNow.value(distanceAt(change.position.x, size.width.toFloat(), length))
                        }
                    },
            ) { drawProfile(series, cursorM, line, cursorColour) }
            if (band.isNotEmpty()) {
                Canvas(Modifier.padding(top = BAND_GAP).height(BAND_HEIGHT).fillMaxWidth()) {
                    drawBand(band, length)
                    cursorM?.let {
                        val x = (it / length * size.width).toFloat()
                        drawLine(cursorColour, Offset(x, 0f), Offset(x, size.height), strokeWidth = CURSOR_STROKE_PX)
                    }
                }
            }
        }
    }
}

/** The highest and lowest point, each beside the point it names (the line's own scale), never overlapping. */
@Composable
private fun RangeLabels(series: ProfileSeries, highest: String, lowest: String, rangeDescription: String?, modifier: Modifier) {
    val style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    val colour = MaterialTheme.colorScheme.onSurfaceVariant
    val padPx = with(LocalDensity.current) { PAD.toPx() }
    Layout(
        content = {
            Text(highest, style = style, color = colour)
            Text(lowest, style = style, color = colour)
        },
        modifier = modifier.clearAndSetSemantics { rangeDescription?.let { contentDescription = it } },
    ) { measurables, constraints ->
        val (top, bottom) = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val height = constraints.maxHeight
        val scale = ProfileScale.of(series.elevationsM, height.toFloat(), padPx)
        val known = series.elevationsM.filter { !it.isNaN() }
        fun centredAt(y: Float?, h: Int, fallback: Int) =
            y?.let { (it - h / 2f).toInt() }?.coerceIn(0, (height - h).coerceAtLeast(0)) ?: fallback
        val topY = centredAt(scale?.y(known.maxOrNull() ?: 0.0), top.height, 0)
        val bottomY = centredAt(scale?.y(known.minOrNull() ?: 0.0), bottom.height, height - bottom.height)
            .coerceAtLeast(topY + top.height)
        val width = maxOf(top.width, bottom.width)
        layout(width, height) {
            top.placeRelative(width - top.width, topY)
            bottom.placeRelative(width - bottom.width, bottomY)
        }
    }
}

/**
 * The cursor's distance and elevation, centred over the cursor and kept inside the chart. Screen
 * readers hear the same from the profile itself, so the label is hidden from them.
 */
@Composable
private fun CursorLabel(label: String?, fraction: Double, style: TextStyle, height: Dp) {
    Layout(
        content = {
            if (label != null) {
                Text(
                    label,
                    style = style,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics { testTag = CURSOR_LABEL_TAG },
                )
            }
        },
        modifier = Modifier.fillMaxWidth().height(height),
    ) { measurables, constraints ->
        val text = measurables.firstOrNull()?.measure(constraints.copy(minWidth = 0, minHeight = 0))
        layout(constraints.maxWidth, constraints.maxHeight) {
            text?.place(cursorLabelX(fraction, constraints.maxWidth.toFloat(), text.width.toFloat()).toInt(), 0)
        }
    }
}

/** Where the cursor label starts: centred on the cursor at [fraction] of the chart, but never outside it. */
internal fun cursorLabelX(fraction: Double, chartWidth: Float, labelWidth: Float): Float =
    (fraction.toFloat() * chartWidth - labelWidth / 2).coerceIn(0f, (chartWidth - labelWidth).coerceAtLeast(0f))

internal const val CURSOR_LABEL_TAG = "profile-cursor-label"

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

/**
 * Where elevations go on the chart: the highest point at the top and the lowest at the bottom
 * (inside [padPx]); a trail with less than 10 m of relief is drawn centred in a 10 m span, so it
 * doesn't look steep. The labels use the same scale, so they meet the line.
 */
internal class ProfileScale private constructor(
    private val low: Double,
    private val span: Double,
    private val heightPx: Float,
    private val padPx: Float,
) {
    fun y(elevationM: Double): Float = (padPx + (heightPx - 2 * padPx) * (1 - (elevationM - low) / span)).toFloat()

    companion object {
        fun of(elevationsM: DoubleArray, heightPx: Float, padPx: Float): ProfileScale? {
            val known = elevationsM.filter { !it.isNaN() }
            if (known.isEmpty()) return null
            val relief = known.max() - known.min()
            val span = relief.coerceAtLeast(MIN_SPAN_M)
            return ProfileScale(known.min() - (span - relief) / 2, span, heightPx, padPx)
        }
    }
}

/** The line per part (never across a gap or a point without elevation), and the cursor. */
private fun DrawScope.drawProfile(series: ProfileSeries, cursorM: Double?, line: Color, cursorColour: Color) {
    val length = series.lengthM
    val scale = ProfileScale.of(series.elevationsM, size.height, PAD.toPx()) ?: return
    if (length <= 0) return
    fun x(d: Double) = (d / length * size.width).toFloat()
    fun y(e: Double) = scale.y(e)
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
private val PAD = 4.dp

/** Space above the chart for the cursor label (at least; it grows with the font), kept even without a cursor. */
private val LABEL_ROW = 20.dp
private val CHART_HEIGHT = 120.dp
private val BAND_HEIGHT = 12.dp
private val BAND_GAP = 4.dp
private const val CURSOR_STROKE_PX = 3f
