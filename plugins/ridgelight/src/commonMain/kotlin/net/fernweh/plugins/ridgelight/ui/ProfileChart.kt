package net.fernweh.plugins.ridgelight.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.fernweh.designsystem.DataPalette
import net.fernweh.designsystem.DataPattern
import net.fernweh.designsystem.LocalDataPalette
import net.fernweh.designsystem.drawPatternLine
import net.fernweh.designsystem.intervals
import net.fernweh.plugins.ridgelight.RidgeLightState
import net.fernweh.plugins.ridgelight.dayOf
import net.fernweh.plugins.ridgelight.hourAndMinuteOf
import net.fernweh.plugins.ridgelight.resources.Res
import net.fernweh.plugins.ridgelight.resources.clouds
import net.fernweh.plugins.ridgelight.resources.terrain
import net.fernweh.plugins.ridgelight.utcAt
import net.ridgelight.core.weather.CloudColumn
import net.ridgelight.core.weather.Sky
import net.ridgelight.core.weather.SkyLight
import net.ridgelight.core.weather.SkyModel
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private val RIGHT = 4.dp
private val TOP = 6.dp
private val BAR = 10.dp
private val BAR_GAP = 4.dp
private val AXIS = 20.dp
private val SNAP = 10.dp
private val PROFILE = 150.dp

private val AXIS_LABEL = 11.sp
private val BAR_LABEL = 10.sp
private val TICK_LABEL = 10.sp

private const val HOUR_MS = 3_600_000L
private const val AREA_ALPHA = 0.3f
private const val MIN_RANGE_M = 50.0

/**
 * Ridge Light's profile, as in its own app: the elevation coloured by the light at the time each
 * part is reached (terrain and clouds combined when there is a sky report), two bars under it on
 * the same x-axis for the causes (the terrain's light, and the clouds above the hiker, empty with
 * [cloudsNote] in it without a report), the forecast cloud at each height faintly behind, breaks
 * as rings, and the places reached at each full hour. Colours come from the host's palette;
 * patterns only with high-contrast lines.
 *
 * Tapping or dragging anywhere picks the moment the hiker passes that point ([onScrub], seconds
 * after departure); near a break it snaps to the break. For screen readers it is an adjustable
 * control: [description] says what it shows, [position] where the cursor is, and [actions] jump
 * to the next change of light and similar.
 */
@Composable
@Suppress("CyclomaticComplexMethod") // one drawing, in the order it is layered
internal fun ProfileChart(
    state: RidgeLightState,
    words: SectionWords,
    cursorSeconds: Double?,
    onScrub: (Double) -> Unit,
    hint: String?,
    cloudsNote: String?,
    description: String,
    position: String,
    actions: List<CustomAccessibilityAction>,
    modifier: Modifier = Modifier,
) {
    val result = state.result
    val sky = state.sky
    val measurer = rememberTextMeasurer()
    val palette = LocalDataPalette.current
    val axis = MaterialTheme.colorScheme.onSurfaceVariant
    val cursorColour = MaterialTheme.colorScheme.onSurface
    val cursorFill = MaterialTheme.colorScheme.surface
    val cloudColour = MaterialTheme.colorScheme.onSurfaceVariant
    val track = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f)
    val nodes = result.route.nodes
    val elevations = remember(result) { nodes.map { it.elevation }.filter { it.isFinite() } }
    if (elevations.isEmpty()) return
    val minE = elevations.min()
    val maxE = max(elevations.max(), minE + MIN_RANGE_M)
    val length = result.route.length
    val scrub by rememberUpdatedState(onScrub)
    val terrainLabel = words.get(Res.string.terrain)
    val cloudsLabel = words.get(Res.string.clouds)
    val maxLabel = words.metres(maxE)
    val minLabel = words.metres(minE)
    // The left margin holds the bar names and heights: as wide as the longest, in this language and font size.
    val density = LocalDensity.current
    val leftPx = remember(terrainLabel, cloudsLabel, maxLabel, minLabel, density) {
        val widest = listOf(terrainLabel to BAR_LABEL, cloudsLabel to BAR_LABEL, maxLabel to AXIS_LABEL, minLabel to AXIS_LABEL)
            .maxOf { (text, size) -> measurer.measure(text, TextStyle(fontSize = size)).size.width }
        widest + with(density) { 6.dp.toPx() }
    }
    // Rows for the bars and the hour axis: as tall as their labels, which grow with the font size.
    val (barPitch, axisHeight) = remember(terrainLabel, density) {
        val label = with(density) { measurer.measure(terrainLabel, TextStyle(fontSize = BAR_LABEL)).size.height.toDp() }
        val tick = with(density) { measurer.measure("00:00", TextStyle(fontSize = TICK_LABEL)).size.height.toDp() }
        maxOf(BAR + BAR_GAP, label) to maxOf(AXIS, tick + 6.dp)
    }
    val bars = BAR_GAP * 2 + barPitch + BAR
    val lights = remember(result, sky) { result.samples.indices.map { SkyLight.of(result.samples[it].light, sky?.stepSky?.get(it)?.sky) } }

    val input = Modifier.scrubbing(result) { x, width ->
        val left = leftPx
        val right = width - RIGHT.toPx()
        fun xOf(d: Double) = left + (right - left) * (d / length).toFloat()
        val near = result.breaks.minByOrNull { abs(xOf(it.distance) - x) }?.takeIf { abs(xOf(it.distance) - x) <= SNAP.toPx() }
        scrub(near?.stop?.startSeconds ?: result.secondsAt(((x - left) / (right - left)).coerceIn(0f, 1f) * length))
    }
    val semantics = Modifier.semantics {
        contentDescription = description
        stateDescription = position
        progressBarRangeInfo = ProgressBarRangeInfo((cursorSeconds ?: 0.0).toFloat(), 0f..result.duration.toFloat())
        setProgress { value ->
            scrub(value.toDouble().coerceIn(0.0, result.duration))
            true
        }
        customActions = actions
    }
    Canvas(modifier.fillMaxWidth().height(TOP + PROFILE + bars + axisHeight).then(semantics).then(input)) {
        val left = leftPx
        val right = size.width - RIGHT.toPx()
        val top = TOP.toPx()
        val bottom = top + PROFILE.toPx()
        fun x(d: Double) = left + (right - left) * (d / length).toFloat()
        fun y(e: Double) = bottom - (bottom - top) * ((e - minE) / (maxE - minE)).toFloat()
        val terrainTop = bottom + BAR_GAP.toPx() * 2
        val cloudsTop = terrainTop + barPitch.toPx()
        val barsBottom = cloudsTop + BAR.toPx()
        val steps = result.route.steps

        sky?.let { drawClouds(it.columns, cloudColour, minE, maxE, Bounds(left, right, top, bottom), ::x) }
        label(measurer, maxLabel, Offset(0f, top), axis)
        label(measurer, minLabel, Offset(0f, bottom - AXIS_LABEL.toPx() * 1.3f), axis)
        hint?.let { label(measurer, it, Offset(left + 6.dp.toPx(), top), axis.copy(alpha = 0.8f)) }

        // The area under each step in its light, then the line along runs of one light (so patterns run on).
        for ((i, step) in steps.withIndex()) {
            val a = step.start
            val b = step.end
            if (!a.elevation.isFinite() || !b.elevation.isFinite()) continue
            val area = Path().apply {
                moveTo(x(a.distance), bottom)
                lineTo(x(a.distance), y(a.elevation))
                lineTo(x(b.distance), y(b.elevation))
                lineTo(x(b.distance), bottom)
                close()
            }
            drawPath(area, palette.colour(lights[i].dataClass()).copy(alpha = AREA_ALPHA))
        }
        val lineWidth = 2.5.dp.toPx()
        for (run in runsOf(lights, steps.map { it.start.elevation.isFinite() && it.end.elevation.isFinite() })) {
            val path = Path().apply {
                val first = steps[run.first].start
                moveTo(x(first.distance), y(first.elevation))
                for (i in run) lineTo(x(steps[i].end.distance), y(steps[i].end.elevation))
            }
            drawClassPath(path, palette, lights[run.first], lineWidth)
        }
        drawLine(axis.copy(alpha = 0.5f), Offset(left, bottom), Offset(right, bottom), 1.dp.toPx())

        // The causes, on the same x-axis: terrain light, and the clouds above the hiker.
        val barHeight = BAR.toPx()
        drawRect(track, Offset(left, terrainTop), Size(right - left, barHeight))
        drawRect(track, Offset(left, cloudsTop), Size(right - left, barHeight))
        val terrain = result.samples.map { SkyLight.of(it.light, null) }
        if (palette.highContrast) {
            for (run in runsOf(terrain, steps.map { true })) {
                val light = terrain[run.first]
                drawPatternLine(
                    palette.colour(light.dataClass()),
                    palette.pattern(light.dataPattern()),
                    Offset(x(steps[run.first].start.distance), terrainTop + barHeight / 2),
                    Offset(x(steps[run.last].end.distance), terrainTop + barHeight / 2),
                    barHeight * BAR_LINE,
                )
            }
        }
        for ((i, step) in steps.withIndex()) {
            val x0 = x(step.start.distance)
            val w = max(1f, x(step.end.distance) - x0)
            if (!palette.highContrast) drawRect(palette.colour(terrain[i].dataClass()), Offset(x0, terrainTop), Size(w, barHeight))
            val alpha = sky?.let { skyAlpha(it.stepSky[i].sky) } ?: 0f
            if (alpha > 0f) drawRect(cloudColour.copy(alpha = alpha), Offset(x0, cloudsTop), Size(w, barHeight))
        }
        barLabel(measurer, terrainLabel, terrainTop + barHeight / 2, axis)
        barLabel(measurer, cloudsLabel, cloudsTop + barHeight / 2, axis)
        if (sky == null && cloudsNote != null) {
            val layout = measurer.measure(cloudsNote, TextStyle(fontSize = 9.sp, color = axis))
            drawText(layout, topLeft = Offset((left + right - layout.size.width) / 2, cloudsTop + (barHeight - layout.size.height) / 2))
        }

        // Breaks: a ring in the colour of most of the break, and a mark across the bars.
        for ((k, b) in result.breaks.withIndex()) {
            val node = nodes[b.stop.node]
            val bx = x(node.distance)
            drawLine(cursorColour.copy(alpha = 0.5f), Offset(bx, terrainTop), Offset(bx, barsBottom), 1.5.dp.toPx())
            if (!node.elevation.isFinite()) continue
            val main = b.pieces.indices.groupBy { p -> SkyLight.of(b.pieces[p].sample.light, sky?.breakSky?.get(k)?.get(p)?.sky) }
                .maxBy { (_, ps) -> ps.sumOf { b.pieces[it].endSeconds - b.pieces[it].startSeconds } }.key
            val at = Offset(bx, y(node.elevation))
            drawCircle(palette.colour(main.dataClass()), 6.dp.toPx(), at)
            drawCircle(cursorColour, 6.dp.toPx(), at, style = Stroke(1.5.dp.toPx()))
        }

        // Full hours, where the hiker is then.
        val tickTop = barsBottom + 2.dp.toPx()
        val (h, _) = hourAndMinuteOf(result.departureUtc)
        var hour = utcAt(dayOf(result.departureUtc), h, 0) + HOUR_MS
        val arrival = result.timeAt(result.duration)
        var lastLabelEnd = Float.NEGATIVE_INFINITY
        while (hour <= arrival) {
            val seconds = (hour - result.departureUtc) / MS_PER_S
            val hx = x(result.momentAt(seconds).distance)
            drawLine(axis.copy(alpha = 0.6f), Offset(hx, tickTop), Offset(hx, tickTop + 4.dp.toPx()), 1.dp.toPx())
            val text = words.clock(hour)
            val w = measurer.measure(text, TextStyle(fontSize = TICK_LABEL)).size.width
            val lx = (hx - w / 2).coerceIn(left - 8.dp.toPx(), size.width - w)
            if (lx > lastLabelEnd + 4.dp.toPx()) {
                drawText(measurer, text, Offset(lx, tickTop + 4.dp.toPx()), TextStyle(fontSize = TICK_LABEL, color = axis))
                lastLabelEnd = lx + w
            }
            hour += HOUR_MS
        }

        // Cursor, across the profile and the bars.
        if (cursorSeconds != null) {
            val d = result.momentAt(cursorSeconds.coerceIn(0.0, result.duration)).distance
            val cx = x(d)
            val dashes = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            drawLine(cursorColour, Offset(cx, top), Offset(cx, barsBottom), 1.dp.toPx(), pathEffect = dashes)
            val e = result.route.elevationAt(d)
            if (e.isFinite()) {
                drawCircle(cursorColour, 6.dp.toPx(), Offset(cx, y(e)))
                drawCircle(cursorFill, 3.dp.toPx(), Offset(cx, y(e)))
            }
        }
    }
}

private const val MS_PER_S = 1000.0

/** The terrain bar's line with high-contrast lines, as a share of the bar. */
private const val BAR_LINE = 0.6f

/** Index ranges of consecutive steps in the same light (and drawable, by [drawable]). */
internal fun runsOf(lights: List<SkyLight>, drawable: List<Boolean>): List<IntRange> {
    val out = ArrayList<IntRange>()
    var i = 0
    while (i < lights.size) {
        var j = i
        while (j < lights.size && drawable[j] && lights[j] == lights[i]) j++
        if (j > i) out += i until j
        i = maxOf(j, i + 1)
    }
    return out
}

/** The profile's line for one run: solid with round ends, or the class's pattern with high-contrast lines. */
private fun DrawScope.drawClassPath(path: Path, palette: DataPalette, light: SkyLight, width: Float) {
    val pattern = palette.pattern(light.dataPattern())
    val round = pattern == DataPattern.SOLID || pattern == DataPattern.DOTTED || pattern == DataPattern.DASH_DOT ||
        pattern == DataPattern.DASH_DOT_DOT
    val effect = pattern.intervals(round && pattern != DataPattern.SOLID)?.let { iv ->
        PathEffect.dashPathEffect(FloatArray(iv.size) { iv[it] * width })
    }
    drawPath(
        path,
        palette.colour(light.dataClass()),
        style = Stroke(width, cap = if (round) StrokeCap.Round else StrokeCap.Butt, join = StrokeJoin.Round, pathEffect = effect),
    )
}

/** How grey the clouds bar is for a sky, as in Ridge Light's own app. */
@Suppress("MagicNumber") // the companion app's values
internal fun skyAlpha(s: Sky): Float = when (s) {
    Sky.CLEAR -> 0f
    Sky.THIN_CLOUD -> 0.18f
    Sky.PARTLY_CLOUDY -> 0.42f
    Sky.OVERCAST -> 0.68f
    Sky.IN_CLOUD -> 0.95f
}

/** Taps and horizontal drags report their x position (and the element's width) to [at]. */
private fun Modifier.scrubbing(key: Any, at: Density.(x: Float, width: Float) -> Unit): Modifier =
    pointerInput(key) {
        detectTapGestures { at(it.x, size.width.toFloat()) }
    }.pointerInput(key) {
        detectHorizontalDragGestures(onDragStart = { at(it.x, size.width.toFloat()) }) { change, _ ->
            change.consume()
            at(change.position.x, size.width.toFloat())
        }
    }

/** The profile's plot area. */
private class Bounds(val left: Float, val right: Float, val top: Float, val bottom: Float)

/**
 * Cloud cover by height between levels, as faint grey with opacity by cover; cloud above the
 * chart shows as a strip along its top edge.
 */
private fun DrawScope.drawClouds(columns: List<CloudColumn>, colour: Color, minE: Double, maxE: Double, b: Bounds, x: (Double) -> Float) {
    fun y(e: Double) = b.bottom - (b.bottom - b.top) * ((e - minE) / (maxE - minE)).toFloat()
    val strip = 5.dp.toPx()
    clipRect(b.left, b.top, b.right, b.bottom) {
        for (c in columns) {
            val p = c.profile ?: continue
            val x0 = x(c.fromDistance)
            val x1 = max(x(c.toDistance), x0 + 1f)
            for (k in 0 until p.heights.size - 1) {
                val lo = max(p.heights[k], minE)
                val hi = min(p.heights[k + 1], maxE)
                val cover = (p.cover[k] + p.cover[k + 1]) / 2
                if (hi > lo && cover >= FAINT) {
                    drawRect(colour.copy(alpha = (CLOUD_ALPHA * cover).toFloat()), Offset(x0, y(hi)), Size(x1 - x0, y(lo) - y(hi)))
                }
            }
            // Low and mid-level cloud above the chart (not the thin high cloud).
            val above = p.heights.indices.filter { p.heights[it] > maxE && p.heights[it] < SkyModel.HIGH_CLOUD_M }
                .maxOfOrNull { p.cover[it] } ?: 0.0
            if (above >= FAINT) drawRect(colour.copy(alpha = (STRIP_ALPHA * above).toFloat()), Offset(x0, b.top), Size(x1 - x0, strip))
        }
    }
}

private const val FAINT = 0.05
private const val CLOUD_ALPHA = 0.35
private const val STRIP_ALPHA = 0.5

private fun DrawScope.label(m: TextMeasurer, text: String, at: Offset, colour: Color) {
    drawText(m, text, at, TextStyle(fontSize = AXIS_LABEL, color = colour))
}

/** A bar's name in the left margin, centred on [centreY]. */
private fun DrawScope.barLabel(m: TextMeasurer, text: String, centreY: Float, colour: Color) {
    val layout = m.measure(text, TextStyle(fontSize = BAR_LABEL, color = colour))
    drawText(layout, topLeft = Offset(0f, centreY - layout.size.height / 2))
}
