package net.fernweh.maps

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import net.fernweh.net.Gateway
import net.fernweh.net.HostRule
import org.maplibre.compose.resource.MapResourceKind
import org.maplibre.compose.resource.MapResourceLoad
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapsTest {
    private val fetched = mutableListOf<String>()
    private val gateway = Gateway(
        "Fernweh-Android/test",
        listOf(HostRule(TileSets.OPENFREEMAP_HOST, "base map"), HostRule(TileSets.MAPTERHORN_HOST, "terrain")),
        MockEngine { request ->
            synchronized(fetched) { fetched += request.url.toString() }
            respond(request.url.encodedPath, HttpStatusCode.OK)
        },
    )
    private val store = TileStore(Files.createTempDirectory("tiles").resolve("tiles.db").toString())
    private val resources = MapResources(gateway, store)

    @Test
    fun recognisesTileUrlsWhateverTheVersionPath() {
        assertEquals(
            TileKey("openfreemap", 14, 8551, 5787),
            TileSets.keyOf("https://tiles.openfreemap.org/backup_planet/20261122_124456_pt/14/8551/5787.pbf"),
        )
        assertEquals(TileKey("mapterhorn", 12, 2137, 1446), TileSets.keyOf("https://tiles.mapterhorn.com/12/2137/1446.webp"))
        assertNull(TileSets.keyOf("https://tiles.openfreemap.org/fonts/Noto%20Sans%20Regular/0-255.pbf"))
    }

    @Test
    fun countsTilesOfAnArea() {
        // About 10 x 7 km around Lauterbrunnen.
        val area = Bounds(7.85, 46.56, 7.98, 46.62)
        assertEquals(1, TileMath.count(area, 0..0))
        assertEquals(TileMath.tiles("t", area, 10..14).count(), TileMath.count(area, 10..14))
        val estimate = AreaDownloader(gateway, store).estimate(area, listOf(AreaLayer(TileSets.openFreeMap, 0..14)))
        assertTrue(estimate.withinLimits, "$estimate")
        val alps = Bounds(6.0, 45.5, 11.0, 47.8)
        assertTrue(!AreaDownloader(gateway, store).estimate(alps, listOf(AreaLayer(TileSets.openFreeMap, 0..14))).withinLimits)
    }

    @Test
    fun servesStoredTilesWithoutTheNetworkAndStoredResourcesOffline() = runTest {
        val key = TileKey("openfreemap", 14, 8551, 5787)
        store.putTiles(listOf(key to byteArrayOf(1, 2, 3)))
        val tile = resources.resolve("https://tiles.openfreemap.org/planet/v1/14/8551/5787.pbf", MapResourceKind.Tile, null, false)
        assertContentEquals(byteArrayOf(1, 2, 3), assertIs<MapResourceLoad.Bytes>(tile).bytes)
        assertTrue(fetched.isEmpty())

        val tileJson = "https://tiles.openfreemap.org/backup_planet"
        assertIs<MapResourceLoad.Bytes>(resources.resolve(tileJson, MapResourceKind.Source, null, false))
        assertEquals(1, fetched.size)
        gateway.offline.value = true
        assertIs<MapResourceLoad.Bytes>(resources.resolve(tileJson, MapResourceKind.Source, null, false))
        val missing = resources.resolve("https://tiles.openfreemap.org/planet/v1/14/1/1.pbf", MapResourceKind.Tile, null, false)
        assertIs<MapResourceLoad.Failed>(missing)
        assertEquals(1, fetched.size)
    }

    @Test
    fun storedGlyphsAreServedWithoutAskingTheNetwork() = runTest {
        val glyphs = "https://tiles.openfreemap.org/fonts/Noto%20Sans%20Regular/0-255.pbf"
        store.putResource(glyphs, byteArrayOf(9), null)
        assertIs<MapResourceLoad.Bytes>(resources.resolve(glyphs, MapResourceKind.Glyphs, null, false))
        assertTrue(fetched.isEmpty())
    }

    @Test
    fun estimatesFollowMeasuredSizesPerZoom() {
        // With sizes measured in the Alps, about 40 x 40 km fits one OpenFreeMap download (50 MB);
        // 100 x 100 km takes several user-started downloads.
        val small = Bounds(7.65, 46.42, 8.17, 46.78)
        val large = Bounds(7.3, 46.2, 8.6, 47.1)
        val layers = listOf(AreaLayer(TileSets.openFreeMap, 0..14))
        val downloader = AreaDownloader(gateway, store)
        assertTrue(downloader.estimate(small, layers).withinLimits, "${downloader.estimate(small, layers)}")
        assertTrue(!downloader.estimate(large, layers).withinLimits, "${downloader.estimate(large, layers)}")
    }

    @Test
    fun liveTilesAreNotStoredButResourcesAre() = runTest {
        resources.resolve("https://tiles.openfreemap.org/planet/v1/10/534/361.pbf", MapResourceKind.Tile, null, false)
        resources.resolve("https://tiles.openfreemap.org/fonts/Noto%20Sans%20Regular/0-255.pbf", MapResourceKind.Glyphs, null, false)
        assertNull(store.tile(TileKey("openfreemap", 10, 534, 361)))
        assertTrue(store.resource("https://tiles.openfreemap.org/fonts/Noto%20Sans%20Regular/0-255.pbf") != null)
    }

    @Test
    fun downloadsAnAreaOnceThroughTheGateway() = runTest {
        val area = Bounds(7.90, 46.58, 7.92, 46.60)
        val layers = listOf(AreaLayer(TileSets.mapterhorn, 10..12, TileSets.MAPTERHORN_TEMPLATE))
        val expected = TileMath.count(area, 10..12)
        val sprite = "https://tiles.openfreemap.org/sprites/ofm_f384/ofm.json"
        val first = AreaDownloader(gateway, store).download(area, layers, listOf(sprite)) {}
        assertEquals(expected, first.done)
        assertEquals(0, first.failed)
        assertEquals(expected, store.summary()["mapterhorn"]?.first)
        assertTrue(fetched.all { it.startsWith("https://tiles.mapterhorn.com/") || it.endsWith("ofm.json") })
        val second = AreaDownloader(gateway, store).download(area, layers, emptyList()) {}
        assertEquals(0, second.total)
    }

    @Test
    fun aLayerWithoutTemplateCountsAsFailedInsteadOfCrashing() = runTest {
        val area = Bounds(7.90, 46.58, 7.92, 46.60)
        val layers = listOf(AreaLayer(TileSets.openFreeMap, 10..12, template = null))
        val result = AreaDownloader(gateway, store).download(area, layers, emptyList()) {}
        assertEquals(TileMath.count(area, 10..12), result.failed)
        assertEquals(result.total, result.done)
    }
}
