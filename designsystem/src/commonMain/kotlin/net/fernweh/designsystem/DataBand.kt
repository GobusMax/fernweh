package net.fernweh.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

/**
 * Colours of classed stretches along a trail (Ridge Light's light classes), the same on the map,
 * in the profile's band and in the legend. They reach 3:1 against the base map's areas, the band's
 * [track] and the white [gap] between dashes (ContrastTest); each class also has its own pattern.
 */
object DataColours {
    val sun = Color(0xFFA84300)
    val shade = Color(0xFF3C4F76)
    val night = Color(0xFF212121)
    val unknown = Color(0xFF616161)

    /** The band's background: the base map's own, so the band looks like the line on the map. */
    val track = Color(0xFFF8F4F0)

    /** Between dashes: the white casing on the map. */
    val gap = Color.White
}

/** How a class's line is drawn, so classes never differ by colour alone. */
enum class DataPattern { SOLID, DASHED, DOTTED, DASH_DOT }

/** A stretch of the trail, [fromM] to [toM], in [colour] and [pattern]. */
data class BandPiece(val fromM: Double, val toM: Double, val colour: Color, val pattern: DataPattern)

/** The pattern as seen, in line widths: on, off, on, off (a dot is one width long). */
@Suppress("MagicNumber") // the patterns themselves
private fun DataPattern.seen(): FloatArray? = when (this) {
    DataPattern.SOLID -> null
    DataPattern.DASHED -> floatArrayOf(2f, 1.5f)
    DataPattern.DOTTED -> floatArrayOf(1f, 1.5f)
    DataPattern.DASH_DOT -> floatArrayOf(2f, 1.2f, 1f, 1.2f)
}

/**
 * Dash intervals in line widths (on, off, …) that draw this pattern. Round caps add half a width at
 * each end of every dash, so with [roundCaps] each dash is a width shorter (a dot: almost none) and
 * each gap a width longer; otherwise dots and dashes would close the gaps.
 */
fun DataPattern.intervals(roundCaps: Boolean): FloatArray? = seen()?.let { seen ->
    if (!roundCaps) seen else FloatArray(seen.size) { i -> if (i % 2 == 0) maxOf(seen[i] - 1f, DOT) else seen[i] + 1f }
}

/** A dash that round caps turn into a dot (MapLibre and Skia draw nothing for an empty one). */
private const val DOT = 0.01f

/** Draws [pieces] of a [lengthM]-long trail as a line along this scope's width, on the band's track. */
internal fun DrawScope.drawBand(pieces: List<BandPiece>, lengthM: Double) {
    val y = size.height / 2
    drawLine(DataColours.track, Offset(0f, y), Offset(size.width, y), strokeWidth = size.height)
    if (lengthM <= 0) return
    val stroke = size.height * BAND_LINE
    for (p in pieces) {
        val x0 = (p.fromM / lengthM * size.width).toFloat()
        val x1 = (p.toM / lengthM * size.width).toFloat()
        drawPatternLine(p.colour, p.pattern, Offset(x0, y), Offset(x1, y), stroke)
    }
}

private fun DrawScope.drawPatternLine(colour: Color, pattern: DataPattern, from: Offset, to: Offset, stroke: Float) {
    // Dots are round caps on (almost) empty dashes; solid and dashed lines keep their ends square.
    val round = pattern == DataPattern.DOTTED || pattern == DataPattern.DASH_DOT
    val effect = pattern.intervals(round)?.let { PathEffect.dashPathEffect(FloatArray(it.size) { i -> it[i] * stroke }) }
    drawLine(colour, from, to, strokeWidth = stroke, cap = if (round) StrokeCap.Round else StrokeCap.Butt, pathEffect = effect)
}

/** A short sample of a class's line, for legends. Decorative: the legend's text names the class. */
@Composable
fun PatternSwatch(colour: Color, pattern: DataPattern, modifier: Modifier = Modifier) {
    // Long and thin enough for two dashes or several dots: the pattern is what tells classes apart.
    Canvas(modifier.size(width = 44.dp, height = 12.dp)) {
        val y = size.height / 2
        drawLine(DataColours.track, Offset(0f, y), Offset(size.width, y), strokeWidth = size.height)
        val stroke = size.height * SWATCH_LINE
        drawPatternLine(colour, pattern, Offset(stroke, y), Offset(size.width - stroke, y), stroke)
    }
}

private const val BAND_LINE = 0.6f
private const val SWATCH_LINE = 0.4f
