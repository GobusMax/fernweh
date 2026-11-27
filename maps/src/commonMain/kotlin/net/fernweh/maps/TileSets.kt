package net.fernweh.maps

/** One tile of a [TileSet]. Stored tiles are keyed like this, not by URL, so they survive URL changes. */
data class TileKey(val set: String, val z: Int, val x: Int, val y: Int)

/**
 * A tile set the map shows and can keep offline. [pattern] recognises the set's tile URLs (with
 * groups for z, x and y), whatever version path the provider puts in them. [kilobytesByZoom] are
 * typical tile sizes per zoom, measured in the Alps (step-1 spike), for download estimates; zooms
 * past the list use its last value.
 */
class TileSet(val id: String, val host: String, val maxZoom: Int, private val kilobytesByZoom: List<Int>, private val pattern: Regex) {
    fun keyOf(url: String): TileKey? = pattern.matchEntire(url)?.destructured?.let { (z, x, y) ->
        TileKey(id, z.toInt(), x.toInt(), y.toInt())
    }

    fun typicalBytes(z: Int): Long = kilobytesByZoom[z.coerceAtMost(kilobytesByZoom.lastIndex)] * 1024L
}

/** The tile sets the app knows (docs/adr/0004-endpoints-and-terms.md). */
object TileSets {
    const val OPENFREEMAP_HOST = "tiles.openfreemap.org"
    const val MAPTERHORN_HOST = "tiles.mapterhorn.com"

    /** OpenFreeMap vector tiles. The version path changes weekly; the URL template comes from its TileJSON. */
    val openFreeMap = TileSet(
        "openfreemap", OPENFREEMAP_HOST, maxZoom = 14,
        kilobytesByZoom = listOf(100, 250, 1600, 1100, 800, 600, 450, 400, 360, 300, 180, 100, 60, 35, 30),
        Regex("""https://tiles\.openfreemap\.org/(?:planet|backup_planet)/[^/]+/(\d+)/(\d+)/(\d+)\.pbf"""),
    )

    /** Natural Earth shaded relief, which the Liberty style shows up to zoom 6. */
    val naturalEarth = TileSet(
        "ne2sr", OPENFREEMAP_HOST, maxZoom = 6, kilobytesByZoom = listOf(200, 200, 250, 250, 260, 300, 320),
        Regex("""https://tiles\.openfreemap\.org/natural_earth/ne2sr/(\d+)/(\d+)/(\d+)\.png"""),
    )

    /** Mapterhorn terrain: Terrarium-encoded 512 px WebP, used up to zoom 12. */
    val mapterhorn = TileSet(
        "mapterhorn", MAPTERHORN_HOST, maxZoom = 12,
        kilobytesByZoom = listOf(120, 125, 200, 180, 190, 210, 270, 270, 270, 240, 200, 160, 170),
        Regex("""https://tiles\.mapterhorn\.com/(\d+)/(\d+)/(\d+)\.webp"""),
    )
    const val MAPTERHORN_TEMPLATE = "https://tiles.mapterhorn.com/{z}/{x}/{y}.webp"
    const val NATURAL_EARTH_TEMPLATE = "https://tiles.openfreemap.org/natural_earth/ne2sr/{z}/{x}/{y}.png"

    val all = listOf(openFreeMap, naturalEarth, mapterhorn)

    fun keyOf(url: String): TileKey? = all.firstNotNullOfOrNull { it.keyOf(url) }

    fun byId(id: String): TileSet? = all.firstOrNull { it.id == id }
}

fun String.fillTemplate(key: TileKey): String =
    replace("{z}", key.z.toString()).replace("{x}", key.x.toString()).replace("{y}", key.y.toString())
