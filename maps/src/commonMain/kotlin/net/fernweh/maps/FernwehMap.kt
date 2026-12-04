package net.fernweh.maps

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import org.maplibre.compose.overlay.LocalViewportInsets
import org.maplibre.compose.overlay.MapOverlay
import org.maplibre.compose.overlay.DisappearingCompassButton
import org.maplibre.compose.overlay.DisappearingScaleBar
import org.maplibre.compose.overlay.MaplibreLogo
import org.maplibre.compose.interaction.BearingTargets
import org.maplibre.compose.interaction.MapInteractions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.UiComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import org.maplibre.compose.map.MapUiOptions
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
    // Labels follow the phone's text size (Android 14 scales large text less than small, as here).
    val labelScale = with(LocalDensity.current) { LABEL_SP.sp.toPx() / LABEL_SP.dp.toPx() }.toDouble()
    val style by produceState<String?>(null, baseMap, labelScale) {
        value = scaleLabels(baseMap.styleJson(), labelScale)
    }
    // The map's content is set once; reading this state inside it redraws the outlines when they change.
    val currentOutlines = rememberUpdatedState(outlines)
    val json = style ?: return null
    return rememberMapState(
        baseStyle = BaseStyle.Json(json),
        initialCameraPosition = CameraPosition(center = Position(start.lon, start.lat), zoom = start.zoom),
        content = {
            TerrainShading()
            Outlines(currentOutlines.value)
            if (overlay != null && trailStyle != null) {
                // Trails go above roads but below the labels, which stay readable; the profile
                // cursor and the user's position go on top of everything.
                Anchor.Below(FIRST_LABEL_LAYER) {
                    TrailLayers(overlay, trailStyle)
                    RecordingLayers(overlay, trailStyle)
                }
                MarkerLayers(overlay, trailStyle)
            }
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
    ) {
        maxZoom = TileSets.mapterhorn.maxZoom
        // Declared for correctness; maplibre-compose 0.20's (i) doesn't list it (it shows the
        // base style's tile set credits only), so About > Map and data sources credits Mapterhorn.
        attributionHtml = MAPTERHORN_ATTRIBUTION
    }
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

/** Mapterhorn asks to be credited, with its sources (docs/adr/0004); the app lists them in About. */
private const val MAPTERHORN_ATTRIBUTION = "<a href=\"https://mapterhorn.com/attribution\">© Mapterhorn</a>"

/** A typical label size; how much the phone enlarges it scales all labels. */
private const val LABEL_SP = 12
private const val FIRST_LABEL_LAYER = "waterway_line_label"
private const val CARDINALS = 4
private const val SNAP_DEGREES = 10.0
private val CASING_WIDTH = 5.dp
private val LINE_WIDTH = 2.5.dp

/**
 * The map view. [insets] is the part of the map covered by other UI (status bar, sheet): the
 * camera fits into what is left, and the controls (scale and compass at the top, MapLibre's logo
 * and the credit at the bottom) stay clear of it. The credit is a small line that goes after five
 * seconds or the first touch, once per session (MapLibre's attribution bar took the whole width);
 * tapping it calls [onCredit]. Tilt is off; [turning] says whether and how readily two fingers
 * turn the map (turns snap to the four cardinal directions); [onPanStart] is called when the user
 * starts panning (it ends follow mode).
 */
@Composable
fun FernwehMap(
    state: MapState,
    modifier: Modifier = Modifier,
    insets: PaddingValues = PaddingValues(0.dp),
    turning: TurnGesture = TurnGesture.Easy,
    onPanStart: () -> Unit = {},
    onCredit: () -> Unit = {},
) {
    val onPan = rememberUpdatedState(onPanStart)
    val interactions = remember(turning.enabled) {
        MapInteractions {
            camera {
                pitch { enabled = false }
                rotate {
                    enabled = turning.enabled
                    snapping { targets = BearingTargets.evenlySpaced(count = CARDINALS); tolerance = SNAP_DEGREES }
                }
                pan { onStart { onPan.value() } }
            }
        }
    }
    val ui = remember(turning.startDegrees) { MapUiOptions { bindings { transform { rotate { startAngle = turning.startDegrees } } } } }
    val timer = remember { CreditTimer() }
    var credit by remember { mutableStateOf(!CreditSession.over) }
    val hideCredit = {
        credit = false
        CreditSession.over = true
    }
    MaplibreMap(
        // Any touch on the map (seen before the map handles it) ends the credit.
        modifier = modifier.pointerInput(credit) {
            if (credit) awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); hideCredit() }
        },
        state = state,
        viewportInsets = insets,
        interactions = interactions,
        uiOptions = ui,
    ) {
        // As MapLibre's default controls, without its attribution bar: clear of the covered parts, then a margin.
        Box(Modifier.fillMaxSize().padding(LocalViewportInsets.current).padding(MapOverlay.Spacing)) {
            DisappearingScaleBar(
                { state.viewport?.metersPerDpAtCenter ?: 0.0 },
                { state.cameraPosition.zoom },
                Modifier.align(Alignment.TopStart),
            )
            DisappearingCompassButton(Modifier.align(Alignment.TopEnd))
            MaplibreLogo(Modifier.align(Alignment.BottomStart))
            MapCredit(credit, timer, onTimeUp = hideCredit, onClick = onCredit, modifier = Modifier.align(Alignment.BottomEnd))
        }
    }
}

/**
 * How two fingers turn the map: not at all, or once they have twisted by [startDegrees]. A larger
 * angle keeps a pinch from turning the map by accident.
 */
data class TurnGesture(val enabled: Boolean, val startDegrees: Double) {
    companion object {
        /** MapLibre's own behaviour. */
        val Easy = TurnGesture(enabled = true, startDegrees = 3.0)
    }
}
