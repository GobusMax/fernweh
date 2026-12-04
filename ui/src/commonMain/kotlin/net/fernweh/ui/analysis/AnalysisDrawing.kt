package net.fernweh.ui.analysis

import androidx.compose.ui.graphics.Color
import net.fernweh.core.geo.LatLon
import net.fernweh.core.track.ProfilePoint
import net.fernweh.designsystem.BandPiece
import net.fernweh.designsystem.DataClass
import net.fernweh.designsystem.DataPalette
import net.fernweh.designsystem.DataPattern
import net.fernweh.designsystem.intervals
import net.fernweh.maps.ClassedLines
import net.fernweh.plugin.api.AnalysisResult
import net.fernweh.plugin.api.DataColour
import net.fernweh.plugin.api.LegendEntry
import net.fernweh.plugin.api.LinePattern

/** The host's class for a plugin's colour token (docs/adr/0002-plugin-api.md: the host draws). */
fun DataColour.dataClass(): DataClass = when (this) {
    DataColour.SUN -> DataClass.SUN
    DataColour.PARTLY_SUN -> DataClass.PARTLY_SUN
    DataColour.CLOUDED -> DataClass.CLOUDED
    DataColour.SHADE -> DataClass.SHADE
    DataColour.NIGHT -> DataClass.NIGHT
    DataColour.UNKNOWN -> DataClass.UNKNOWN
}

fun LinePattern.pattern(): DataPattern = when (this) {
    LinePattern.SOLID -> DataPattern.SOLID
    LinePattern.DASHED -> DataPattern.DASHED
    LinePattern.DOTTED -> DataPattern.DOTTED
    LinePattern.DASH_DOT -> DataPattern.DASH_DOT
    LinePattern.LONG_DASH -> DataPattern.LONG_DASH
    LinePattern.DASH_DOT_DOT -> DataPattern.DASH_DOT_DOT
}

/** How [palette] draws a legend entry: its colour and pattern. */
fun LegendEntry.colourIn(palette: DataPalette): Color = palette.colour(colour.dataClass())

fun LegendEntry.patternIn(palette: DataPalette): DataPattern = palette.pattern(pattern.pattern())

private fun AnalysisResult.legendOf(classId: String): LegendEntry? = legend.firstOrNull { it.classId == classId }

/** The stretches as the profile's band; stretches of a class the legend doesn't name are left out. */
fun bandOf(result: AnalysisResult, palette: DataPalette): List<BandPiece> = result.stretches.mapNotNull { s ->
    result.legendOf(s.classId)?.let { BandPiece(s.fromM, s.toM, it.colourIn(palette), it.patternIn(palette)) }
}

/** The legend's name for the class at [distanceM] (for the profile's spoken cursor), or null. */
fun classAt(result: AnalysisResult, distanceM: Double): String? =
    result.stretches.firstOrNull { distanceM >= it.fromM && distanceM < it.toM }?.let { result.legendOf(it.classId)?.label }
        ?: result.stretches.lastOrNull()?.takeIf { distanceM == it.toM }?.let { result.legendOf(it.classId)?.label }

/**
 * The stretches as lines on the map, one entry per class: each stretch cut out of the trail's
 * [points] (interpolated at its ends), split where the trail has a gap between parts.
 */
fun classedLines(points: List<ProfilePoint>, result: AnalysisResult, palette: DataPalette): List<ClassedLines> =
    result.stretches.groupBy { it.classId }.mapNotNull { (classId, stretches) ->
        val legend = result.legendOf(classId) ?: return@mapNotNull null
        val lines = stretches.flatMap { cut(points, it.fromM, it.toM) }
        ClassedLines(lines, legend.colourIn(palette), legend.patternIn(palette).intervals(roundCaps = true)?.toList())
    }

/** The trail between [from] and [to] metres, one line per part it touches. */
private fun cut(points: List<ProfilePoint>, from: Double, to: Double): List<List<LatLon>> {
    val lines = mutableListOf<List<LatLon>>()
    for (part in points.groupBy { it.part }.entries.sortedBy { it.key }.map { it.value }) {
        val first = part.first().distanceM
        val last = part.last().distanceM
        if (part.size < 2 || to <= first || from >= last) continue
        val line = mutableListOf(at(part, maxOf(from, first)))
        part.filter { it.distanceM > from && it.distanceM < to }.forEach { line += LatLon(it.lat, it.lon) }
        line += at(part, minOf(to, last))
        lines += line.zipWithNext().filter { (a, b) -> a != b }.map { it.first }.plus(line.last()).let { if (it.size < 2) line else it }
    }
    return lines
}

/** The point [d] metres along one part, interpolated. */
private fun at(part: List<ProfilePoint>, d: Double): LatLon {
    val i = part.indexOfFirst { it.distanceM >= d }.let { if (it <= 0) 1 else it }
    val a = part[i - 1]
    val b = part[i]
    val f = if (b.distanceM > a.distanceM) ((d - a.distanceM) / (b.distanceM - a.distanceM)).coerceIn(0.0, 1.0) else 0.0
    return LatLon(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f)
}
