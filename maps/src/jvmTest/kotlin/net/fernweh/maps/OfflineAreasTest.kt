package net.fernweh.maps

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import net.fernweh.core.geo.LatLon
import net.fernweh.net.Gateway
import net.fernweh.net.HostRule
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OfflineAreasTest {
    private val dir = Files.createTempDirectory("areas")
    private val path = dir.resolve("tiles.db").toString()
    private val store = TileStore(path, now = { 1_000L })
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val requests = AtomicInteger()

    /** Mapterhorn only, so tests need neither the bundled style nor OpenFreeMap's TileJSON. */
    private val terrainOnly = object : OfflineSource {
        override val layers = listOf(AreaLayer(TileSets.mapterhorn, 8..12))
        override fun corridorLayers(radiusMeters: Double) = layers.map { CorridorLayer(it.set, it.zooms, radiusMeters) }
        override suspend fun templates() = mapOf(TileSets.mapterhorn.id to TileSets.MAPTERHORN_TEMPLATE)
        override fun offlineResources() = emptyList<String>()
    }

    private fun gateway(gate: CompletableDeferred<Unit>? = null) = Gateway(
        "Fernweh-Android/test",
        listOf(HostRule(TileSets.MAPTERHORN_HOST, "terrain")),
        MockEngine { request ->
            gate?.await()
            requests.incrementAndGet()
            respond(request.url.encodedPath, HttpStatusCode.OK)
        },
    )

    private fun areas(gateway: Gateway = gateway()) = OfflineAreas(store, terrainOnly, AreaDownloader(gateway, store), scope)

    @AfterTest
    fun tearDown() = scope.cancel()

    private val lauterbrunnen = Bounds(7.88, 46.57, 7.94, 46.61)
    private val wengen = Bounds(7.91, 46.59, 7.97, 46.63)

    @Test
    fun overlappingAreasShareTilesAndDeletingKeepsWhatTheOtherUses() = runBlocking<Unit> {
        val a = TileMath.tiles("t", lauterbrunnen, 14..14).toSet()
        val b = TileMath.tiles("t", wengen, 14..14).toSet()
        val shared = a intersect b
        assertTrue(shared.isNotEmpty() && shared.size < a.size, "the test areas overlap partly")
        val idA = store.createArea("A", AreaKind.REGION, null, lauterbrunnen, a)
        val idB = store.createArea("B", AreaKind.REGION, null, wengen, b)
        store.putTiles((a + b).map { it to ByteArray(100) })

        val usage = store.areas().associate { it.first.id to it.second }
        assertEquals(AreaUsage(a.size, a.size, a.size * 100L, (a - shared).size * 100L), usage[idA])

        store.deleteArea(idA)
        assertEquals((a - shared).toList(), store.missing(a - shared))
        assertTrue(store.missing(b).isEmpty(), "tiles of B stay")
        assertEquals(AreaUsage(b.size, b.size, b.size * 100L, b.size * 100L), store.areas().single().second)

        store.deleteArea(idB)
        assertEquals(0, store.summary().values.sumOf { it.first })
        assertTrue(store.areas().isEmpty())
    }

    @Test
    fun tilesDownloadedBeforeAreasExistedBecomeOneArea() = runBlocking<Unit> {
        val legacy = dir.resolve("legacy.db").toString()
        BundledSQLiteDriver().open(legacy).apply {
            execSQL(
                "CREATE TABLE tile (tile_set TEXT NOT NULL, z INTEGER NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, " +
                    "data BLOB NOT NULL, PRIMARY KEY (tile_set, z, x, y)) WITHOUT ROWID",
            )
            execSQL("INSERT INTO tile VALUES ('openfreemap', 14, 8550, 5786, x'01'), ('openfreemap', 14, 8551, 5787, x'0203')")
            close()
        }
        val (record, usage) = TileStore(legacy, now = { 5L }).areas().single()
        assertNull(record.name)
        assertTrue(record.complete)
        assertEquals(AreaUsage(2, 2, 3, 3), usage)
        assertEquals(TileMath.bounds(14, 8550..8551, 5786..5787), record.bounds)
    }

    @Test
    fun aCorridorFollowsTheTrailAndAddsWhatPluginsDeclare() {
        // 10 km east along 46.6° N.
        val line = listOf(LatLon(46.6, 7.80), LatLon(46.6, 7.93))
        val near = AreaPlanner.corridor(listOf(line), listOf(CorridorLayer(TileSets.openFreeMap, 14..14, 2_000.0)))
        val onLine = TileMath.tiles(TileSets.openFreeMap.id, Bounds(7.80, 46.6, 7.93, 46.6), 14..14).toSet()
        assertTrue(near.containsAll(onLine))
        // 2 km either side is 4 km across; z14 tiles there are about 1.7 km tall.
        val rows = near.map { it.y }.toSet()
        assertTrue(rows.size in 3..4, "rows: ${rows.size}")
        val far = TileKey(TileSets.openFreeMap.id, 14, TileMath.x(7.86, 14), TileMath.y(46.66, 14))
        assertTrue(far !in near, "6.7 km north is outside")

        val withPlugin = AreaPlanner.corridor(
            listOf(line),
            listOf(CorridorLayer(TileSets.openFreeMap, 14..14, 2_000.0), CorridorLayer(TileSets.mapterhorn, 10..10, 46_000.0)),
        )
        val terrain = withPlugin.filter { it.set == TileSets.mapterhorn.id }
        assertTrue(terrain.size >= 9, "46 km either side spans several z10 tiles each way: ${terrain.size}")
        assertEquals(near, withPlugin.filter { it.set == TileSets.openFreeMap.id }.toSet())
    }

    @Test
    fun separateSegmentsAreNotJoined() {
        val west = listOf(LatLon(46.6, 7.0), LatLon(46.6, 7.01))
        val east = listOf(LatLon(46.6, 8.0), LatLon(46.6, 8.01))
        val tiles = AreaPlanner.corridor(listOf(west, east), listOf(CorridorLayer(TileSets.openFreeMap, 14..14, 500.0)))
        val between = TileKey(TileSets.openFreeMap.id, 14, TileMath.x(7.5, 14), TileMath.y(46.6, 14))
        assertTrue(between !in tiles)
    }

    @Test
    fun onlyTilesNotYetStoredCountAgainstTheLimits() = runBlocking<Unit> {
        val offline = areas()
        val first = offline.planRegion(lauterbrunnen)
        assertEquals(0, first.alreadyStored)
        store.putTiles(first.tiles.take(5).map { it to ByteArray(1) })
        val again = offline.planRegion(lauterbrunnen)
        assertEquals(5, again.alreadyStored)
        assertEquals(first.tiles.size - 5, again.toFetch.tiles)
    }

    @Test
    fun downloadsAnAreaAndReportsItComplete() = runBlocking<Unit> {
        val offline = areas()
        val plan = offline.planRegion(lauterbrunnen)
        val id = offline.start(plan, "Lauterbrunnen")
        val done = withTimeout(TIMEOUT) { offline.summary.first { s -> s?.areas?.singleOrNull()?.status == AreaStatus.Complete } }!!
        val area = done.areas.single()
        assertEquals(id, area.id)
        assertEquals(plan.tiles.size, area.usage.storedTiles)
        assertEquals(plan.tiles.size, requests.get())
        assertTrue(done.storedBytes > 0)
    }

    @Test
    fun anAreaStartedOfflineStaysIncompleteUntilResumed() = runBlocking<Unit> {
        val gateway = gateway()
        val offline = areas(gateway)
        gateway.offline.value = true
        val plan = offline.planRegion(lauterbrunnen)
        val id = offline.start(plan, null)
        val stopped = withTimeout(TIMEOUT) { offline.summary.first { s -> s?.areas?.singleOrNull()?.status is AreaStatus.Incomplete } }!!
        assertEquals(AreaStatus.Incomplete(plan.tiles.size), stopped.areas.single().status)
        assertEquals(0, requests.get(), "nothing sent while offline")

        gateway.offline.value = false
        offline.resume(id)
        withTimeout(TIMEOUT) { offline.summary.first { s -> s?.areas?.singleOrNull()?.status == AreaStatus.Complete } }
    }

    @Test
    fun stoppingKeepsWhatIsStoredAndDeletingDuringADownloadLeavesNothing() = runBlocking<Unit> {
        val gate = CompletableDeferred<Unit>()
        val offline = areas(gateway(gate))
        val id = offline.start(offline.planRegion(lauterbrunnen), "A")
        withTimeout(TIMEOUT) { offline.summary.first { s -> s?.areas?.singleOrNull()?.status is AreaStatus.Downloading } }
        offline.stop(id)
        val stopped = withTimeout(TIMEOUT) { offline.summary.first { s -> s?.areas?.singleOrNull()?.status is AreaStatus.Incomplete } }
        assertNotNull(stopped)

        offline.resume(id)
        withTimeout(TIMEOUT) { offline.summary.first { s -> s?.areas?.singleOrNull()?.status is AreaStatus.Downloading } }
        offline.delete(id)
        gate.complete(Unit)
        val empty = withTimeout(TIMEOUT) { offline.summary.first { s -> s?.areas?.isEmpty() == true } }!!
        assertEquals(0L, empty.storedBytes)
        assertEquals(0, store.summary().values.sumOf { it.first }, "no tiles written after the delete")
    }

    @Test
    fun deletingATrailDeletesItsCorridorOnly() = runBlocking<Unit> {
        val offline = areas()
        val line = listOf(listOf(LatLon(46.59, 7.90), LatLon(46.60, 7.92)))
        offline.start(offline.planTrail(line), "Trail", AreaKind.TRAIL, trailId = "trail-1")
        offline.start(offline.planRegion(wengen), "Wengen")
        withTimeout(TIMEOUT) { offline.summary.first { s -> s?.areas?.size == 2 && s.areas.all { it.status == AreaStatus.Complete } } }
        offline.deleteTrail("trail-1")
        val left = withTimeout(TIMEOUT) { offline.summary.first { s -> s?.areas?.size == 1 } }!!
        assertEquals("Wengen", left.areas.single().record.name)
        assertIs<AreaStatus.Complete>(left.areas.single().status)
        assertTrue(store.missing(offline.planRegion(wengen).tiles).isEmpty(), "shared tiles stay with Wengen")
    }

    @Test
    fun aNewStoreGivesFreedSpaceBack() = runBlocking<Unit> {
        val fresh = dir.resolve("fresh.db").toString()
        TileStore(fresh, now = { 0L }).apply { areas() }.close()
        val mode = BundledSQLiteDriver().open(fresh).run {
            prepare("PRAGMA auto_vacuum").use { it.step(); it.getLong(0) }.also { close() }
        }
        assertEquals(2L, mode, "incremental auto-vacuum, set before the switch to WAL")
    }

    @Test
    fun theFinishedNoticeWaitsUntilSomeoneCollectsIt() = runBlocking<Unit> {
        val offline = areas()
        val id = offline.start(offline.planRegion(lauterbrunnen), "A")
        withTimeout(TIMEOUT) { offline.summary.first { s -> s?.areas?.singleOrNull()?.status == AreaStatus.Complete } }
        val notice = withTimeout(TIMEOUT) { offline.finished.first() }
        assertEquals(id, notice.id)
        assertEquals(AreaStatus.Complete, notice.status)
    }

    @Test
    fun tilesFetchedBeforeStopAreKept() = runBlocking<Unit> {
        val passed = AtomicInteger()
        val blocked = CompletableDeferred<Unit>()
        val gateway = Gateway(
            "Fernweh-Android/test",
            listOf(HostRule(TileSets.MAPTERHORN_HOST, "terrain")),
            MockEngine { request ->
                if (passed.incrementAndGet() > 3) blocked.await()
                respond(request.url.encodedPath, HttpStatusCode.OK)
            },
        )
        val offline = areas(gateway)
        val id = offline.start(offline.planRegion(lauterbrunnen), "A")
        withTimeout(TIMEOUT) { while (passed.get() < 4 + 3) kotlinx.coroutines.delay(10) } // all workers wait
        offline.stop(id)
        withTimeout(TIMEOUT) { offline.summary.first { s -> s?.areas?.singleOrNull()?.status is AreaStatus.Incomplete } }
        assertEquals(3, store.summary().values.sumOf { it.first }, "the three fetched tiles are stored, not dropped")
    }

    private companion object {
        const val TIMEOUT = 20_000L
    }

    @Test
    fun namingOnlyFillsAMissingName() = runBlocking<Unit> {
        val offline = areas()
        val unnamed = offline.start(offline.planRegion(wengen), null)
        val mine = offline.start(offline.planRegion(wengen), "Mine")
        withTimeout(TIMEOUT) { offline.summary.first { s -> s?.areas?.size == 2 } }
        offline.rename(unnamed, "Wengen", onlyIfUnnamed = true)
        offline.rename(mine, "Lauterbrunnen", onlyIfUnnamed = true)
        val names = withTimeout(TIMEOUT) {
            offline.summary.first { s -> s?.areas?.any { it.record.name == "Wengen" } == true }
        }!!.areas.associate { it.id to it.record.name }
        assertEquals("Wengen", names[unnamed])
        assertEquals("Mine", names[mine], "a name the user gave stays")
    }
}
