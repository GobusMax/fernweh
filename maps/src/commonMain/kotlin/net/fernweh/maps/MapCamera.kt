package net.fernweh.maps

import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import net.fernweh.core.geo.Geo
import org.maplibre.compose.camera.CameraFit
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.map.MapState
import org.maplibre.compose.util.DpPadding
import org.maplibre.spatialk.geojson.BoundingBox
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Position

// Camera and query helpers on the map, so screens never handle MapLibre's types beyond MapState.

/** Where the map looks now. */
fun MapState.view(): MapView = cameraPosition.let { MapView(it.center.latitude, it.center.longitude, it.zoom) }

/** Current visible bounds of [state], or null while the map has no viewport. */
fun MapState.visibleBounds(): Bounds? = getVisibleBounds()?.let {
    Bounds(it.southwest.longitude, it.southwest.latitude, it.northeast.longitude, it.northeast.latitude)
}

/** The map rectangle under [frame] (screen coordinates in the map), or null while the map has no viewport. */
fun MapState.boundsOf(frame: DpRect): Bounds? {
    val corners = listOf(
        DpOffset(frame.left, frame.top),
        DpOffset(frame.right, frame.top),
        DpOffset(frame.left, frame.bottom),
        DpOffset(frame.right, frame.bottom),
    ).map { positionFromScreenLocation(it) ?: return null }
    return Bounds(
        corners.minOf { it.longitude }.coerceAtLeast(-MAX_LON),
        corners.minOf { it.latitude }.coerceAtLeast(-MAX_LAT),
        corners.maxOf { it.longitude }.coerceAtMost(MAX_LON),
        corners.maxOf { it.latitude }.coerceAtMost(MAX_LAT),
    )
}

/**
 * A name for the area under [frame], from the place labels the map shows there: the largest
 * kind of place present (city, then town, village, other, then a lake), and of those the one
 * nearest the middle. Null when nothing is labelled. Works offline: it reads what is drawn.
 */
/**
 * A name for [bounds] as the map shows them now: the largest place labelled inside; or, with
 * [around] > 0, the place nearest the middle within that margin around them (for "Near …" when
 * nothing inside is labelled, as on a glacier). Null while the map has no viewport.
 */
suspend fun MapState.placeNameIn(bounds: Bounds, around: Dp = 0.dp): String? {
    val a = screenLocationFromPosition(Position(bounds.west, bounds.south)) ?: return null
    val b = screenLocationFromPosition(Position(bounds.east, bounds.north)) ?: return null
    val frame = DpRect(minOf(a.x, b.x) - around, minOf(a.y, b.y) - around, maxOf(a.x, b.x) + around, maxOf(a.y, b.y) + around)
    return placeName(frame, nearest = around > 0.dp)
}

/**
 * A name for the area under [frame], from the place labels the map shows there; [nearest] picks
 * the one nearest the middle instead of the largest.
 * @see placeNameIn
 */
suspend fun MapState.placeName(frame: DpRect, nearest: Boolean = false): String? {
    val middle = positionFromScreenLocation(DpOffset((frame.left + frame.right) / 2, (frame.top + frame.bottom) / 2)) ?: return null
    suspend fun candidates(layers: Set<String>, water: Boolean) = queryRenderedFeatures(frame, layers).mapNotNull { feature ->
        val props = feature.properties ?: return@mapNotNull null
        val name = (props["name:latin"] ?: props["name"])?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val at = (feature.geometry as? Point)?.coordinates
        if (name == null || at == null) return@mapNotNull null
        val distance = Geo.distance(at.latitude, at.longitude, middle.latitude, middle.longitude)
        PlaceCandidate(name, props["class"]?.jsonPrimitive?.contentOrNull, distance, water)
    }
    return pickPlace(candidates(PLACE_LAYERS, water = false) + candidates(WATER_LAYERS, water = true), nearest)
}

/** A labelled place in a frame: its [placeClass] ("town"…), distance from the frame's middle, and whether it is water. */
internal data class PlaceCandidate(val name: String, val placeClass: String?, val distanceM: Double, val water: Boolean)

/**
 * The name for a frame: settlements first (the largest kind, then the nearest; or just the
 * nearest when [nearest]); a lake only when no settlement is labelled.
 */
internal fun pickPlace(candidates: List<PlaceCandidate>, nearest: Boolean): String? {
    val pool = candidates.filter { !it.water }.ifEmpty { candidates }
    fun rank(c: PlaceCandidate) = PLACE_CLASSES.indexOf(c.placeClass).let { if (it < 0) PLACE_CLASSES.size else it }
    val order = if (nearest) compareBy<PlaceCandidate> { it.distanceM } else compareBy({ rank(it) }, { it.distanceM })
    return pool.minWithOrNull(order)?.name
}

/** Changes the zoom by [delta], keeping the centre (the non-drag way to zoom). */
suspend fun MapState.zoomBy(delta: Double) = animateCamera(CameraUpdate(zoom = cameraPosition.zoom + delta))

/**
 * Shows [bounds] whole, with a margin, in the part of the map not covered by the insets given to
 * [FernwehMap] (status bar, sheet), and clear of MapLibre's attribution at the bottom.
 */
suspend fun MapState.show(bounds: Bounds) = fitCameraToBounds(
    BoundingBox(bounds.west, bounds.south, bounds.east, bounds.north),
    CameraFit(fitPadding = DpPadding(FIT_MARGIN, FIT_MARGIN, FIT_MARGIN_END, FIT_MARGIN_BOTTOM)),
)

private val FIT_MARGIN = 32.dp

/** Clear of the map buttons at the right edge. */
private val FIT_MARGIN_END = 88.dp
private val FIT_MARGIN_BOTTOM = 64.dp

/** The map's rotation in degrees clockwise from north. */
val MapState.bearing: Double get() = cameraPosition.bearing

suspend fun MapState.northUp() = animateCamera(CameraUpdate(bearing = 0.0))

/** Centres the map on a position (follow mode), turning it to [bearing] when given. */
suspend fun MapState.moveTo(lat: Double, lon: Double, bearing: Double?) =
    animateCamera(CameraUpdate(center = Position(lon, lat), bearing = bearing))

private const val MAX_LAT = 85.0
private const val MAX_LON = 180.0
private val PLACE_LAYERS = setOf("label_city_capital", "label_city", "label_town", "label_village", "label_other")

/** A lake's name names a frame without any settlement. */
private val WATER_LAYERS = setOf("water_name_point_label")
private val PLACE_CLASSES = listOf("city", "town", "village")
