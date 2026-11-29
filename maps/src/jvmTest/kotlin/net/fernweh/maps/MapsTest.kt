package net.fernweh.maps

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.launch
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

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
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
    private val store = TileStore(Files.createTempDirectory("tiles").resolve("tiles.db").toString(), now = { 0L })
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
        val estimate = estimate(area, listOf(AreaLayer(TileSets.openFreeMap, 0..14)))
        assertTrue(estimate.withinLimits, "$estimate")
        val alps = Bounds(6.0, 45.5, 11.0, 47.8)
        assertTrue(!estimate(alps, listOf(AreaLayer(TileSets.openFreeMap, 0..14))).withinLimits)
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
        assertTrue(estimate(small, layers).withinLimits, "${estimate(small, layers)}")
        assertTrue(!estimate(large, layers).withinLimits, "${estimate(large, layers)}")
    }

    @Test
    fun liveTilesAreNotStoredButResourcesAre() = runTest {
        resources.resolve("https://tiles.openfreemap.org/planet/v1/10/534/361.pbf", MapResourceKind.Tile, null, false)
        resources.resolve("https://tiles.openfreemap.org/fonts/Noto%20Sans%20Regular/0-255.pbf", MapResourceKind.Glyphs, null, false)
        assertNull(store.tile(TileKey("openfreemap", 10, 534, 361)))
        assertTrue(store.resource("https://tiles.openfreemap.org/fonts/Noto%20Sans%20Regular/0-255.pbf") != null)
    }

    @Test
    fun downloadsTilesOnceThroughTheGateway() = runTest {
        val area = Bounds(7.90, 46.58, 7.92, 46.60)
        val keys = TileMath.tiles(TileSets.mapterhorn.id, area, 10..12).toList()
        val sprite = "https://tiles.openfreemap.org/sprites/ofm_f384/ofm.json"
        val templates = mapOf(TileSets.mapterhorn.id to TileSets.MAPTERHORN_TEMPLATE)
        val first = AreaDownloader(gateway, store).fetch(keys, templates, listOf(sprite)) {}
        assertEquals(keys.size, first.done)
        assertEquals(0, first.failed)
        assertEquals(keys.size, store.summary()["mapterhorn"]?.first)
        assertTrue(fetched.all { it.startsWith("https://tiles.mapterhorn.com/") || it.endsWith("ofm.json") })
        assertTrue(store.missing(keys).isEmpty())
    }

    @Test
    fun aSetWithoutTemplateCountsAsFailedInsteadOfCrashing() = runTest {
        val keys = TileMath.tiles(TileSets.openFreeMap.id, Bounds(7.90, 46.58, 7.92, 46.60), 10..12).toList()
        val result = AreaDownloader(gateway, store).fetch(keys, mapOf(TileSets.openFreeMap.id to null), emptyList()) {}
        assertEquals(keys.size, result.failed)
        assertEquals(result.total, result.done)
    }

    @Test
    fun aTileTheProviderLacksIsStoredEmptyAndServedAsNoContent() = runTest {
        val missingEverywhere = Gateway(
            "Fernweh-Android/test",
            listOf(HostRule(TileSets.MAPTERHORN_HOST, "terrain")),
            MockEngine { respond("", HttpStatusCode.NotFound) },
        )
        val key = TileKey(TileSets.mapterhorn.id, 12, 0, 0)
        val templates = mapOf(key.set to TileSets.MAPTERHORN_TEMPLATE)
        val result = AreaDownloader(missingEverywhere, store).fetch(listOf(key), templates, emptyList()) {}
        assertEquals(0, result.failed)
        assertContentEquals(ByteArray(0), store.tile(key))
        val url = "https://tiles.mapterhorn.com/12/0/0.webp"
        val load = MapResources(missingEverywhere, store).resolve(url, MapResourceKind.Tile, null, false)
        assertIs<MapResourceLoad.NoContent>(load)
    }

    @Test
    fun aCachedEtagWithoutItsDataIsNotSentSoTheAnswerIsNeverEmpty() = runTest {
        val seen = mutableListOf<String?>()
        val revalidating = Gateway(
            "Fernweh-Android/test",
            listOf(HostRule(TileSets.OPENFREEMAP_HOST, "base map")),
            MockEngine { request ->
                val etag = request.headers["If-None-Match"]
                seen += etag
                if (etag != null) respond("", HttpStatusCode.NotModified) else respond("tile", HttpStatusCode.OK)
            },
        )
        val url = "https://tiles.openfreemap.org/planet/v1/12/2137/1447.pbf"
        val load = MapResources(revalidating, store).resolve(url, MapResourceKind.Tile, priorEtag = "\"abc\"", hasPriorData = false)
        assertIs<MapResourceLoad.Bytes>(load)
        assertEquals(listOf<String?>(null), seen)
        val revalidated = MapResources(revalidating, store).resolve(url, MapResourceKind.Tile, priorEtag = "\"abc\"", hasPriorData = true)
        assertIs<MapResourceLoad.NotModified>(revalidated)
    }

    @Test
    fun resourcesThatCouldNotBeFetchedCountAsFailures() = runTest {
        val failing = Gateway(
            "Fernweh-Android/test",
            listOf(HostRule(TileSets.OPENFREEMAP_HOST, "base map")),
            MockEngine { respond("", HttpStatusCode.ServiceUnavailable) },
        )
        val sprite = "https://tiles.openfreemap.org/sprites/ofm_f384/ofm.json"
        val result = AreaDownloader(failing, store).fetch(emptyList(), emptyMap(), listOf(sprite)) {}
        assertEquals(1, result.failed, "the area must not count as complete without its sprites")
    }

    @Test
    fun aDownloadUsesTheVectorTemplateOnlyWhenTheServerConfirmsIt() = runTest {
        val tileJson = "https://tiles.openfreemap.org/planet"
        val old = """{"tiles":["https://tiles.openfreemap.org/planet/old/{z}/{x}/{y}.pbf"]}"""
        store.putResource(tileJson, old.encodeToByteArray(), "\"old\"")
        fun baseMap(status: HttpStatusCode, body: String = "") = BaseMap(
            Gateway("Fernweh-Android/test", listOf(HostRule(TileSets.OPENFREEMAP_HOST, "base map")), MockEngine { respond(body, status) }),
            store,
        )
        assertNull(baseMap(HttpStatusCode.ServiceUnavailable).currentTemplate(tileJson), "stale: tiles count as failed")
        assertEquals(
            "https://tiles.openfreemap.org/planet/old/{z}/{x}/{y}.pbf",
            baseMap(HttpStatusCode.NotModified).currentTemplate(tileJson),
        )
        val fresh = """{"tiles":["https://tiles.openfreemap.org/planet/new/{z}/{x}/{y}.pbf"]}"""
        assertEquals(
            "https://tiles.openfreemap.org/planet/new/{z}/{x}/{y}.pbf",
            baseMap(HttpStatusCode.OK, fresh).currentTemplate(tileJson),
        )
    }

    @Test
    fun tileLoadsReportHowTheyEnded() = runTest {
        val seen = mutableListOf<TileLoad>()
        val job = launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) { resources.tileLoads.collect { seen += it } }
        gateway.offline.value = true
        resources.resolve("https://tiles.openfreemap.org/planet/v1/14/1/1.pbf", MapResourceKind.Tile, null, false)
        store.putTiles(listOf(TileKey("openfreemap", 14, 2, 2) to byteArrayOf(1)))
        resources.resolve("https://tiles.openfreemap.org/planet/v1/14/2/2.pbf", MapResourceKind.Tile, null, false)
        gateway.offline.value = false
        resources.resolve("https://tiles.openfreemap.org/planet/v1/14/3/3.pbf", MapResourceKind.Tile, null, false)
        assertEquals(listOf(TileLoad.FAILED, TileLoad.STORED, TileLoad.NETWORK), seen)
        job.cancel()
    }

    private fun estimate(bounds: Bounds, layers: List<AreaLayer>) = AreaEstimate.of(AreaPlanner.region(bounds, layers))
}
