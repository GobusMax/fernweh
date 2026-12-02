package net.fernweh.maps

import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.LocationIndicatorDefaults
import org.maplibre.compose.layers.LocationIndicatorLayer
import org.maplibre.spatialk.geojson.Position
import org.maplibre.spatialk.units.Bearing
import org.maplibre.spatialk.units.extensions.degrees
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import net.fernweh.core.geo.LatLon
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.value.LineCap
import org.maplibre.compose.expressions.value.LineJoin
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.util.MaplibreComposable

/** A trail as the map draws it: its lines (track segments or routes), never joined. */
data class MapTrail(val id: String, val lines: List<List<LatLon>>)

/** The colours trails are drawn in (from the design system's tokens; `:maps` doesn't depend on it). */
data class TrailStyle(
    val line: Color,
    val lineCasing: Color,
    val selected: Color,
    val selectedCasing: Color,
    val cursor: Color,
    val you: Color,
    val recording: Color,
    val recordingCasing: Color,
)

/** One class's stretches: [lines], their [colour], and dash intervals in line widths for round caps ([dash]; null: solid). */
data class ClassedLines(val lines: List<List<LatLon>>, val colour: Color, val dash: List<Float>?)

/**
 * What the map shows on top of the base map, as snapshot state: the library's trails, the
 * selected one, the profile cursor and the user's position, and what taps on trails do.
 */
@Stable
class TrailOverlay {
    var library: List<MapTrail> by mutableStateOf(emptyList())
    var selected: MapTrail? by mutableStateOf(null)
    var cursor: LatLon? by mutableStateOf(null)
    var you: YouAreHere.Fix? by mutableStateOf(null)

    /**
     * The selected trail's stretches by class (such as sun and shade), drawn over it; while set, the
     * selected line underneath turns into the casing colour, which shows between dashes.
     */
    var analysis: List<ClassedLines> by mutableStateOf(emptyList())

    /** The track being recorded, one line per part (no line across a pause or a GPS gap). */
    var recording: List<List<LatLon>> by mutableStateOf(emptyList())

    /** The distinct trails under a tap on the library's lines, topmost first. */
    var onTrailsTapped: (List<String>) -> Unit by mutableStateOf({})

    /** Where a tap on the selected trail hit the map. */
    var onSelectedTapped: (LatLon) -> Unit by mutableStateOf({})
}

/** A GeoJSON FeatureCollection with one MultiLineString per trail and its `id` as a property. */
fun trailsGeoJson(trails: List<MapTrail>): String = trails.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { t ->
    val lines = t.lines.joinToString(",", "[", "]") { line -> line.joinToString(",", "[", "]") { "[${it.lon},${it.lat}]" } }
    """{"type":"Feature","properties":{"id":"${t.id.replace("\"", "")}"},"geometry":{"type":"MultiLineString","coordinates":$lines}}"""
}

/** Trail ids from tapped features: in order, without duplicates (several lines of one trail) or blanks. */
fun distinctTrailIds(featureIds: List<String?>): List<String> = featureIds.filterNotNull().distinct()

/**
 * The library's trails (purple, 3 dp on a 5 dp casing) and the selected one above them (crimson,
 * 5 dp on 8 dp, a filtered source of its own, never `feature-state`). Taps reach 14 dp beyond a
 * line, so thin lines are easy to hit.
 */
@Composable
@MaplibreComposable
internal fun TrailLayers(overlay: TrailOverlay, style: TrailStyle) {
    val round = const(LineJoin.Round)
    val cap = const(LineCap.Round)
    val libraryJson = remember(overlay.library) { trailsGeoJson(overlay.library) }
    key(libraryJson) {
        val source = rememberGeoJsonSource(GeoJsonData.JsonString(libraryJson))
        LineLayer(
            id = "fernweh-trails-casing",
            source = source,
            color = const(style.lineCasing),
            width = const(5.dp),
            join = round,
            cap = cap,
        )
        LineLayer(
            id = "fernweh-trails",
            source = source,
            color = const(style.line),
            width = const(3.dp),
            join = round,
            cap = cap,
            hitPadding = HIT_PADDING,
            onClick = { features ->
                val ids = distinctTrailIds(features.map { it.properties?.get("id")?.jsonPrimitive?.contentOrNull })
                if (ids.isEmpty()) ClickResult.Pass else ClickResult.Consume.also { overlay.onTrailsTapped(ids) }
            },
        )
    }
    val selected = overlay.selected ?: return
    val selectedJson = remember(selected) { trailsGeoJson(listOf(selected)) }
    key(selectedJson) {
        val source = rememberGeoJsonSource(GeoJsonData.JsonString(selectedJson))
        LineLayer(
            id = "fernweh-selected-casing",
            source = source,
            color = const(style.selectedCasing),
            width = const(8.dp),
            join = round,
            cap = cap,
        )
        LineLayer(
            id = "fernweh-selected",
            source = source,
            // Under an analysis the line becomes the casing colour, which then shows between dashes.
            color = const(if (overlay.analysis.isEmpty()) style.selected else style.selectedCasing),
            width = const(5.dp),
            join = round,
            cap = cap,
            hitPadding = HIT_PADDING,
            onClick = {
                val at = position ?: return@LineLayer ClickResult.Pass
                overlay.onSelectedTapped(LatLon(at.latitude, at.longitude))
                ClickResult.Consume
            },
        )
    }
    overlay.analysis.forEachIndexed { i, classed ->
        val json = remember(classed) { linesGeoJson(classed.lines) }
        key(i, json) {
            val source = rememberGeoJsonSource(GeoJsonData.JsonString(json))
            val dash = classed.dash
            if (dash == null) {
                LineLayer(
                    id = "fernweh-analysis-$i",
                    source = source,
                    color = const(classed.colour),
                    width = const(5.dp),
                    join = round,
                    cap = cap,
                )
            } else {
                LineLayer(
                    id = "fernweh-analysis-$i",
                    source = source,
                    color = const(classed.colour),
                    width = const(5.dp),
                    dasharray = const(dash),
                    join = round,
                    cap = cap,
                )
            }
        }
    }
}

/** [lines] as one MultiLineString feature. */
internal fun linesGeoJson(lines: List<List<LatLon>>): String {
    val coordinates = lines.joinToString(",", "[", "]") { line -> line.joinToString(",", "[", "]") { "[${it.lon},${it.lat}]" } }
    return """{"type":"Feature","properties":{},"geometry":{"type":"MultiLineString","coordinates":$coordinates}}"""
}

/**
 * The profile cursor and the user's position, drawn by MapLibre so they move with the map (Compose
 * markers over the map trail behind the camera). Screen readers get both from the sheet instead.
 */
@Composable
@MaplibreComposable
internal fun MarkerLayers(overlay: TrailOverlay, style: TrailStyle) {
    overlay.cursor?.let { at ->
        val source = rememberGeoJsonSource(GeoJsonData.JsonString(pointGeoJson(at)))
        CircleLayer(
            id = "fernweh-cursor",
            source = source,
            radius = const(6.dp),
            color = const(style.cursor),
            strokeColor = const(Color.White),
            strokeWidth = const(3.dp),
        )
    }
    val you = overlay.you
    LocationIndicatorLayer(
        id = "fernweh-you",
        location = you?.let { Position(it.lon, it.lat) },
        bearing = you?.bearing?.let { Bearing.North + it.degrees },
        accuracyRadiusColor = style.you.copy(alpha = ACCURACY_ALPHA),
        accuracyRadiusBorderColor = style.you,
        bearingAccuracyColor = const(style.you.copy(alpha = BEARING_ALPHA)),
        topImage = LocationIndicatorDefaults.topImage(style.you, Color.White),
        bearingImage = LocationIndicatorDefaults.bearingImage(style.you),
    )
}

/** The recording's track, above the trails (below the labels); redrawn as it grows. */
@Composable
@MaplibreComposable
internal fun RecordingLayers(overlay: TrailOverlay, style: TrailStyle) {
    if (overlay.recording.isEmpty()) return
    val json = remember(overlay.recording) { recordingGeoJson(overlay.recording) }
    key(json) {
        val source = rememberGeoJsonSource(GeoJsonData.JsonString(json))
        val round = const(LineJoin.Round)
        val cap = const(LineCap.Round)
        LineLayer(
            id = "fernweh-recording-casing",
            source = source,
            color = const(style.recordingCasing),
            width = const(8.dp),
            join = round,
            cap = cap,
        )
        LineLayer(id = "fernweh-recording", source = source, color = const(style.recording), width = const(5.dp), join = round, cap = cap)
    }
}

/** The recorded parts as GeoJSON lines (longitude first); a part with a single point isn't drawn yet. */
internal fun recordingGeoJson(parts: List<List<LatLon>>): String =
    parts.filter { it.size >= 2 }.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { part ->
        val coords = part.joinToString(",") { "[${it.lon},${it.lat}]" }
        """{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":[$coords]}}"""
    }

/** A GeoJSON point (longitude first). */
internal fun pointGeoJson(at: LatLon): String = """{"type":"Point","coordinates":[${at.lon},${at.lat}]}"""

private const val ACCURACY_ALPHA = 0.15f
private const val BEARING_ALPHA = 0.35f
private val HIT_PADDING = 14.dp
