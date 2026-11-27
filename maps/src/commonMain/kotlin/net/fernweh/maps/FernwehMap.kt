package net.fernweh.maps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.UiComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import net.fernweh.core.geo.Geo
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.value.HillshadeMethod
import org.maplibre.compose.expressions.value.LineJoin
import org.maplibre.compose.layers.Anchor
import org.maplibre.compose.layers.HillshadeLayer
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.RasterDemEncoding
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.sources.rememberRasterDemTileSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.compose.util.MaplibreComposable
import org.maplibre.spatialk.geojson.BoundingBox
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Position

/**
 * The app's map: the base style, terrain shading, and [outlines] (offline areas, say). Nothing
 * outside :maps sees MapLibre types except [MapState]. Explicitly UI-scoped: it emits nothing,
 * but the compiler would otherwise infer the MapLibre scope from the content lambda and warn at
 * every caller.
 */
@Composable
@UiComposable
fun rememberFernwehMapState(baseMap: BaseMap, start: MapView, outlines: List<Bounds> = emptyList()): MapState? {
    val style by produceState<String?>(null, baseMap) { value = baseMap.styleJson() }
    // The map's content is set once; reading this state inside it redraws the outlines when they change.
    val currentOutlines = rememberUpdatedState(outlines)
    val json = style ?: return null
    return rememberMapState(
        baseStyle = BaseStyle.Json(json),
        initialCameraPosition = CameraPosition(center = Position(start.lon, start.lat), zoom = start.zoom),
        content = {
            TerrainShading()
            Outlines(currentOutlines.value)
        },
    )
}

/** Hillshade from Mapterhorn terrain, above land cover and water, below waterways, roads and labels. */
@Composable
@MaplibreComposable
private fun TerrainShading() {
    val dem = rememberRasterDemTileSource(
        tiles = listOf(TileSets.MAPTERHORN_TEMPLATE),
        tileSize = 512,
        encoding = RasterDemEncoding.Terrarium,
    ) { maxZoom = TileSets.mapterhorn.maxZoom }
    Anchor.Below("waterway_tunnel") {
        HillshadeLayer(
            id = "fernweh-hillshade",
            source = dem,
            method = const(HillshadeMethod.Igor),
            shadowColor = const(Color(0xFF3B3226)),
            highlightColor = const(Color(0x00FFFFFF)),
            exaggeration = const(0.45f),
        )
    }
}

/** Rectangles drawn as a dark line on a light casing, readable on any base map colour. */
@Composable
@MaplibreComposable
private fun Outlines(outlines: List<Bounds>) {
    if (outlines.isEmpty()) return
    val json = outlines.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { b ->
        val ring = listOf(b.west to b.south, b.east to b.south, b.east to b.north, b.west to b.north, b.west to b.south)
            .joinToString(",") { (x, y) -> "[$x,$y]" }
        """{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":[$ring]}}"""
    }
    // The source's data is fixed when created, so new outlines make a new source.
    key(json) {
        val source = rememberGeoJsonSource(GeoJsonData.JsonString(json))
        val round = const(LineJoin.Round)
        LineLayer(id = "fernweh-outline-casing", source = source, color = const(Color.White), width = const(CASING_WIDTH), join = round)
        LineLayer(id = "fernweh-outline", source = source, color = const(OUTLINE), width = const(LINE_WIDTH), join = round)
    }
}

private val OUTLINE = Color(0xFF2F5D8C)
private val CASING_WIDTH = 5.dp
private val LINE_WIDTH = 2.5.dp

@Composable
fun FernwehMap(state: MapState, modifier: Modifier = Modifier) {
    MaplibreMap(modifier = modifier, state = state)
}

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
 * kind of place present (city, then town, village, other), and of those the one nearest the
 * middle. Null when no place is labelled. Works offline: it reads what is drawn.
 */
suspend fun MapState.placeName(frame: DpRect): String? {
    val middle = positionFromScreenLocation(DpOffset((frame.left + frame.right) / 2, (frame.top + frame.bottom) / 2)) ?: return null
    return queryRenderedFeatures(frame, PLACE_LAYERS).mapNotNull { feature ->
        val props = feature.properties ?: return@mapNotNull null
        val name = (props["name:latin"] ?: props["name"])?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val at = (feature.geometry as? Point)?.coordinates
        if (name == null || at == null) return@mapNotNull null
        val rank = PLACE_CLASSES.indexOf(props["class"]?.jsonPrimitive?.contentOrNull).let { if (it < 0) PLACE_CLASSES.size else it }
        Triple(name, rank, Geo.distance(at.latitude, at.longitude, middle.latitude, middle.longitude))
    }.minWithOrNull(compareBy({ it.second }, { it.third }))?.first
}

/** Changes the zoom by [delta], keeping the centre (the non-drag way to zoom). */
suspend fun MapState.zoomBy(delta: Double) = animateCamera(CameraUpdate(zoom = cameraPosition.zoom + delta))

/** Shows [bounds] whole. */
suspend fun MapState.show(bounds: Bounds) = fitCameraToBounds(BoundingBox(bounds.west, bounds.south, bounds.east, bounds.north))

private const val MAX_LAT = 85.0
private const val MAX_LON = 180.0
private val PLACE_LAYERS = setOf("label_city_capital", "label_city", "label_town", "label_village", "label_other")
private val PLACE_CLASSES = listOf("city", "town", "village")
