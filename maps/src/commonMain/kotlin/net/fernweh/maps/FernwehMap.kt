package net.fernweh.maps

import androidx.compose.runtime.Composable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.clearAndSetSemantics
import org.maplibre.compose.interaction.BearingTargets
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.overlay.MapOverlay
import org.maplibre.compose.overlay.MapOverlayScope
import org.maplibre.compose.overlay.include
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
import org.maplibre.compose.camera.CameraFit
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.util.DpPadding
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
fun rememberFernwehMapState(
    baseMap: BaseMap,
    start: MapView,
    outlines: List<Bounds> = emptyList(),
    overlay: TrailOverlay? = null,
    trailStyle: TrailStyle? = null,
): MapState? {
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
            // Trails go above roads but below the labels, which stay readable.
            if (overlay != null && trailStyle != null) Anchor.Below(FIRST_LABEL_LAYER) { TrailLayers(overlay, trailStyle) }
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
private const val FIRST_LABEL_LAYER = "waterway_line_label"
private const val CARDINALS = 4
private const val SNAP_DEGREES = 10.0
private const val HEADING_SPREAD = 0.3f
private const val HEADING_ALPHA = 0.45f
private val CASING_WIDTH = 5.dp
private val LINE_WIDTH = 2.5.dp

/**
 * The map view. [insets] is the part of the map covered by other UI (status bar, sheet): the
 * camera fits into what is left, and MapLibre's controls (compass, scale, attribution) stay clear
 * of it. Tilt is off; rotation snaps to the four cardinal directions; [onPanStart] is called when
 * the user starts panning (it ends follow mode). The profile cursor and the user's position from
 * [overlay] are drawn as small markers above the map, hidden from screen readers: the trail page
 * says the same in words.
 */
@Composable
fun FernwehMap(
    state: MapState,
    modifier: Modifier = Modifier,
    insets: PaddingValues = PaddingValues(0.dp),
    overlay: TrailOverlay? = null,
    trailStyle: TrailStyle? = null,
    onPanStart: () -> Unit = {},
) {
    val onPan = rememberUpdatedState(onPanStart)
    val interactions = remember {
        MapInteractions {
            camera {
                pitch { enabled = false }
                rotate { snapping { targets = BearingTargets.evenlySpaced(count = CARDINALS); tolerance = SNAP_DEGREES } }
                pan { onStart { onPan.value() } }
            }
        }
    }
    MaplibreMap(
        modifier = modifier,
        state = state,
        viewportInsets = insets,
        interactions = interactions,
        overlay = {
            include(MapOverlay.Default)
            if (overlay != null && trailStyle != null) Markers(overlay, trailStyle, mapBearing = state.cameraPosition.bearing)
        },
    )
}

@Composable
private fun MapOverlayScope.Markers(overlay: TrailOverlay, style: TrailStyle, mapBearing: Double) {
    overlay.cursor?.let { at ->
        Box(
            Modifier.placedAt(Position(at.lon, at.lat)).size(16.dp).clearAndSetSemantics {}
                .background(Color.White, CircleShape).padding(3.dp).background(style.cursor, CircleShape),
        )
    }
    overlay.you?.let { fix ->
        Box(Modifier.placedAt(Position(fix.lon, fix.lat)).size(40.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
            fix.bearing?.let { bearing ->
                Canvas(Modifier.size(40.dp).rotate(headingOnScreen(bearing, mapBearing))) {
                    val path = Path().apply {
                        moveTo(size.width / 2, 0f)
                        lineTo(size.width * HEADING_SPREAD, size.height / 2)
                        lineTo(size.width * (1 - HEADING_SPREAD), size.height / 2)
                        close()
                    }
                    drawPath(path, style.you.copy(alpha = HEADING_ALPHA))
                }
            }
            Box(Modifier.size(18.dp).background(Color.White, CircleShape).padding(3.dp).background(style.you, CircleShape))
        }
    }
}
