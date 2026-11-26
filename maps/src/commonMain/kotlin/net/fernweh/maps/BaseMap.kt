package net.fernweh.maps

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.fernweh.maps.resources.Res
import net.fernweh.net.FetchResult
import net.fernweh.net.Gateway

/**
 * The base map: a bundled copy of OpenFreeMap's Liberty style (MIT, after OSM Liberty, BSD), its
 * tile sources, and what an offline area needs from them.
 */
class BaseMap(private val gateway: Gateway, private val store: TileStore) {

    suspend fun styleJson(): String = Res.readBytes(STYLE).decodeToString()

    /** The vector tile URL template, from the TileJSON the style points at (stored for offline use). */
    suspend fun vectorTemplate(): String? {
        val url = Json.parseToJsonElement(styleJson()).jsonObject["sources"]!!.jsonObject["openmaptiles"]!!
            .jsonObject["url"]!!.jsonPrimitive.content
        val bytes = store.resource(url)?.bytes ?: (gateway.get(url) as? FetchResult.Ok)?.also {
            store.putResource(url, it.bytes, it.etag)
        }?.bytes ?: return null
        return Json.parseToJsonElement(bytes.decodeToString()).jsonObject["tiles"]!!.jsonArray[0].jsonPrimitive.content
    }

    /** Glyph ranges for Latin script in the style's fonts, and its sprites. */
    fun offlineResources(): List<String> {
        val fonts = listOf("Noto%20Sans%20Regular", "Noto%20Sans%20Bold", "Noto%20Sans%20Italic")
        val ranges = listOf("0-255", "256-511", "8192-8447")
        val glyphs = fonts.flatMap { f -> ranges.map { r -> "https://tiles.openfreemap.org/fonts/$f/$r.pbf" } }
        val sprites = listOf("", "@2x").flatMap { s -> listOf("json", "png").map { e -> "$SPRITE$s.$e" } }
        return glyphs + sprites
    }

    suspend fun layers(): List<AreaLayer> = listOf(
        AreaLayer(TileSets.openFreeMap, 0..TileSets.openFreeMap.maxZoom, vectorTemplate()),
        AreaLayer(TileSets.naturalEarth, 0..TileSets.naturalEarth.maxZoom, TileSets.NATURAL_EARTH_TEMPLATE),
        AreaLayer(TileSets.mapterhorn, 0..TileSets.mapterhorn.maxZoom, TileSets.MAPTERHORN_TEMPLATE),
    )

    private companion object {
        const val STYLE = "files/styles/liberty.json"
        const val SPRITE = "https://tiles.openfreemap.org/sprites/ofm_f384/ofm"
    }
}
