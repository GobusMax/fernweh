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
class BaseMap(private val gateway: Gateway, private val store: TileStore) : OfflineSource {

    suspend fun styleJson(): String = Res.readBytes(STYLE).decodeToString()

    /** The vector tile URL template for downloads, from the TileJSON the style points at. */
    suspend fun vectorTemplate(): String? = currentTemplate(
        Json.parseToJsonElement(styleJson()).jsonObject["sources"]!!.jsonObject["openmaptiles"]!!.jsonObject["url"]!!.jsonPrimitive.content,
    )

    /**
     * The template from the TileJSON at [tileJsonUrl], only when the server confirms it is current
     * (fresh, or "not modified" for the stored copy). Its version path changes weekly and an old
     * one may be gone: every tile would then come back missing, be stored empty, and the area
     * would look complete but stay blank. Unconfirmed, the download counts these tiles as failed.
     */
    internal suspend fun currentTemplate(tileJsonUrl: String): String? {
        val stored = store.resource(tileJsonUrl)
        val bytes = when (val result = gateway.get(tileJsonUrl, ifNoneMatch = stored?.etag)) {
            is FetchResult.Ok -> result.bytes.also { store.putResource(tileJsonUrl, it, result.etag) }
            FetchResult.NotModified -> stored?.bytes
            else -> null
        } ?: return null
        return Json.parseToJsonElement(bytes.decodeToString()).jsonObject["tiles"]!!.jsonArray[0].jsonPrimitive.content
    }

    /** Glyph ranges for Latin script in the style's fonts, and its sprites. */
    override fun offlineResources(): List<String> {
        val fonts = listOf("Noto%20Sans%20Regular", "Noto%20Sans%20Bold", "Noto%20Sans%20Italic")
        val ranges = listOf("0-255", "256-511", "8192-8447")
        val glyphs = fonts.flatMap { f -> ranges.map { r -> "https://tiles.openfreemap.org/fonts/$f/$r.pbf" } }
        val sprites = listOf("", "@2x").flatMap { s -> listOf("json", "png").map { e -> "$SPRITE$s.$e" } }
        return glyphs + sprites
    }

    /** The tile URL template of each set an area keeps; null when it cannot be resolved now. */
    override suspend fun templates(): Map<String, String?> = mapOf(
        TileSets.openFreeMap.id to vectorTemplate(),
        TileSets.naturalEarth.id to TileSets.NATURAL_EARTH_TEMPLATE,
        TileSets.mapterhorn.id to TileSets.MAPTERHORN_TEMPLATE,
    )

    /** Everything the map shows, at every zoom it uses. */
    override val layers: List<AreaLayer> = listOf(
        AreaLayer(TileSets.openFreeMap, 0..TileSets.openFreeMap.maxZoom),
        AreaLayer(TileSets.naturalEarth, 0..TileSets.naturalEarth.maxZoom),
        AreaLayer(TileSets.mapterhorn, 0..TileSets.mapterhorn.maxZoom),
    )

    /** The base map and its terrain within [radiusMeters] of a trail. */
    override fun corridorLayers(radiusMeters: Double): List<CorridorLayer> =
        layers.map { CorridorLayer(it.set, it.zooms, radiusMeters) }

    private companion object {
        const val STYLE = "files/styles/liberty.json"
        const val SPRITE = "https://tiles.openfreemap.org/sprites/ofm_f384/ofm"
    }
}

/** What offline areas keep of a map: its tile sets, their URL templates, and the resources it draws with. */
interface OfflineSource {
    /** Everything the map shows, at every zoom it uses. */
    val layers: List<AreaLayer>

    /** The same within [radiusMeters] of a trail. */
    fun corridorLayers(radiusMeters: Double): List<CorridorLayer>

    /** The tile URL template of each set; null when it cannot be resolved now. */
    suspend fun templates(): Map<String, String?>

    /** Styles, glyphs and sprites to keep with any area. */
    fun offlineResources(): List<String>
}
