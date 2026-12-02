package net.fernweh.plugin.host

import kotlinx.coroutines.test.runTest
import net.fernweh.plugin.api.SnapshotPoint
import net.fernweh.plugin.api.TerrainNeed
import net.ridgelight.core.dem.TileLevel
import net.ridgelight.core.dem.TilePlanner
import net.ridgelight.core.geo.LatLon
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A loop through the Lauterbrunnen valley, a point every ~40 m (as Ridge Light's bench). */
internal val lauterbrunnen: List<SnapshotPoint> = run {
    val way = listOf(
        46.5985 to 7.9095, 46.5860 to 7.9110, 46.5720 to 7.9080, 46.5560 to 7.9050, 46.5440 to 7.9015, 46.5470 to 7.8915,
        46.5530 to 7.8905, 46.5595 to 7.8925, 46.5700 to 7.8950, 46.5845 to 7.8955, 46.5935 to 7.9020, 46.5985 to 7.9095,
    )
    val pts = mutableListOf<Pair<Double, Double>>()
    for ((a, b) in way.zipWithNext()) {
        val n = maxOf(1, (hypot((b.first - a.first) * 111_000, (b.second - a.second) * 76_000) / 40).toInt())
        for (k in 0 until n) pts += (a.first + (b.first - a.first) * k / n) to (a.second + (b.second - a.second) * k / n)
    }
    pts += way.last()
    pts.mapIndexed { i, (lat, lon) -> SnapshotPoint(i * 40.0, lat, lon, null, 0) }
}

class TerrainTest {
    @Test
    fun decodesASummitBitExact() {
        val bytes = requireNotNull(javaClass.getResource("/terrain/mapterhorn-12-2144-1439.webp")).readBytes()
        val image = requireNotNull(decodeImage(bytes)) { "WebP not decoded" }
        assertEquals(512, image.width)
        assertEquals(512, image.height)
        val h = Terrarium.heights(image.argb)
        // Reference values decoded with libwebp (Pillow); Rigi Kulm is 1,797.5 m.
        assertEquals(1797.0f, h[370 * 512 + 278], "the summit pixel")
        assertEquals(1797.0f, h.max())
        assertEquals(474.5f, h[0])
        assertEquals(774.0f, h[511 * 512 + 511])
        assertEquals(1128.0f, h[400 * 512 + 100])
    }

    @Test
    fun plansTheNeedsAroundTheTrail() {
        val points = lauterbrunnen.map { LatLon(it.lat, it.lon) }
        val mapterhorn = listOf(TerrainNeed(12, 3_600.0, 512), TerrainNeed(10, 46_000.0, 512))
        val engine = TilePlanner.forRoute(points, TilePlanner.MAPTERHORN_LEVELS).map { TerrainKey(it.z, it.x, it.y) }.toSet()
        assertEquals(engine, TerrainPlanner.tiles(mapterhorn, lauterbrunnen), "the host fetches exactly what the engine expects")
        assertTrue(engine.size in 10..60, "${engine.size} tiles")

        val aws = TilePlanner.forRoute(points, TilePlanner.DEFAULT_LEVELS).map { TerrainKey(it.z, it.x, it.y) }.toSet()
        val awsNeeds = TilePlanner.DEFAULT_LEVELS.map { l: TileLevel -> TerrainNeed(l.zoom, l.radiusM, l.tileSize) }
        assertEquals(aws, TerrainPlanner.tiles(awsNeeds, lauterbrunnen))
    }

    @Test
    fun aSinglePointPlansAroundIt() {
        val one = listOf(SnapshotPoint(0.0, 47.0567, 8.4853, null, 0))
        assertTrue(TerrainKey(12, 2144, 1439) in TerrainPlanner.tiles(listOf(TerrainNeed(12, 3_600.0)), one))
        assertEquals(emptySet(), TerrainPlanner.tiles(listOf(TerrainNeed(12, 3_600.0)), emptyList()))
    }
}

class TerrainServiceTest {
    private val needs = listOf(TerrainNeed(12, 3_600.0, 512))
    private val around = listOf(SnapshotPoint(0.0, 47.0567, 8.4853, null, 0))
    private val planned = TerrainPlanner.tiles(needs, around).toList()

    /** Tiles as one byte, their x; decoded to a 2×2 grid of that height. */
    private class FakeTiles(val stored: Set<TerrainKey>, var answer: (TerrainKey) -> TileDownload) : TerrainTiles {
        val downloaded = mutableListOf<TerrainKey>()

        override suspend fun stored(key: TerrainKey) = if (key in stored) byteArrayOf(key.x.toByte()) else null

        override suspend fun download(key: TerrainKey): TileDownload {
            downloaded += key
            return answer(key)
        }
    }

    private val fakeDecode: (ByteArray) -> DecodedImage? = { b ->
        DecodedImage(2, 2, IntArray(4) { 0xFF800000.toInt() or (b[0].toInt() and 0xFF) })
    }

    @Test
    fun storedTilesComeFirstAndMissingOnesAreDownloaded() = runTest {
        val tiles = FakeTiles(stored = setOf(planned.first())) { TileDownload.Ok(byteArrayOf(it.x.toByte())) }
        val progress = mutableListOf<Pair<Int, Int>>()
        val result = TerrainService(tiles, fakeDecode).grids(needs, around) { d, t -> progress += d to t }

        assertEquals(planned.size, result.grids.size)
        assertEquals(0, result.missing)
        assertEquals(planned.drop(1).toSet(), tiles.downloaded.toSet(), "the stored tile is not downloaded")
        assertEquals(planned.size to planned.size, progress.last())
        assertEquals(2, result.grids.first().size)
    }

    @Test
    fun offlineUsesStoredTilesOnly() = runTest {
        val tiles = FakeTiles(stored = setOf(planned.first())) { TileDownload.Offline }
        val result = TerrainService(tiles, fakeDecode).grids(needs, around) { _, _ -> }
        assertEquals(1, result.grids.size)
        assertEquals(planned.size - 1, result.missing)
        assertTrue(result.offline)
    }

    @Test
    fun failedDownloadsAreMissingButNotOffline() = runTest {
        val tiles = FakeTiles(stored = emptySet()) { TileDownload.Failed }
        val result = TerrainService(tiles, fakeDecode).grids(needs, around) { _, _ -> }
        assertEquals(planned.size, result.missing)
        assertEquals(false, result.offline)
    }

    @Test
    fun tilesTheProviderDoesNotHaveAreSkipped() = runTest {
        val tiles = FakeTiles(stored = emptySet()) { TileDownload.NotThere }
        val result = TerrainService(tiles, fakeDecode).grids(needs, around) { _, _ -> }
        assertEquals(0, result.grids.size)
        assertEquals(0, result.missing)
    }

    @Test
    fun aTileThatCannotBeReadIsDownloadedAgain() = runTest {
        // A captive portal (hut Wi-Fi) answers with its login page instead of the tile.
        val tiles = FakeTiles(stored = emptySet()) { TileDownload.Ok("<html>".encodeToByteArray()) }
        val decode: (ByteArray) -> DecodedImage? = { b -> if (b[0] == '<'.code.toByte()) null else fakeDecode(b) }
        val service = TerrainService(tiles, decode)
        assertEquals(planned.size, service.grids(needs, around) { _, _ -> }.missing)

        tiles.answer = { TileDownload.Ok(byteArrayOf(it.x.toByte())) }
        val again = service.grids(needs, around) { _, _ -> }
        assertEquals(0, again.missing, "Try again downloads it again")
        assertEquals(planned.size, again.grids.size)
    }

    @Test
    fun downloadsAreKeptForTheSession() = runTest {
        val tiles = FakeTiles(stored = emptySet()) { TileDownload.Ok(byteArrayOf(it.x.toByte())) }
        val service = TerrainService(tiles, fakeDecode)
        service.grids(needs, around) { _, _ -> }
        tiles.answer = { TileDownload.Offline }
        val again = service.grids(needs, around) { _, _ -> }
        assertEquals(planned.size, again.grids.size)
        assertEquals(0, again.missing)
        assertEquals(planned.size, tiles.downloaded.size, "each tile downloaded once")
    }
}
