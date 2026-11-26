package net.fernweh.maps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.UiComposable
import androidx.compose.ui.graphics.Color
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.value.HillshadeMethod
import org.maplibre.compose.layers.Anchor
import org.maplibre.compose.layers.HillshadeLayer
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.util.MaplibreComposable
import org.maplibre.compose.sources.RasterDemEncoding
import org.maplibre.compose.sources.rememberRasterDemTileSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Position

/**
 * The app's map: the base style plus terrain shading. Nothing outside :maps sees MapLibre types
 * except [MapState]. Explicitly UI-scoped: it emits nothing, but the compiler would otherwise infer
 * the MapLibre scope from the content lambda and warn at every caller.
 */
@Composable
@UiComposable
fun rememberFernwehMapState(baseMap: BaseMap, lat: Double, lon: Double, zoom: Double): MapState? {
    val style by produceState<String?>(null, baseMap) { value = baseMap.styleJson() }
    val json = style ?: return null
    return rememberMapState(
        baseStyle = BaseStyle.Json(json),
        initialCameraPosition = CameraPosition(center = Position(lon, lat), zoom = zoom),
        content = { TerrainShading() },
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

@Composable
fun FernwehMap(state: MapState, modifier: Modifier = Modifier) {
    MaplibreMap(modifier = modifier, state = state)
}

/** Current visible bounds of [state], or null while the map has no viewport. */
fun MapState.visibleBounds(): Bounds? = getVisibleBounds()?.let {
    Bounds(it.southwest.longitude, it.southwest.latitude, it.northeast.longitude, it.northeast.latitude)
}
