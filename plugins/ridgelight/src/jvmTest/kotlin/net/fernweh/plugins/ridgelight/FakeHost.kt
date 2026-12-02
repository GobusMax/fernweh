package net.fernweh.plugins.ridgelight

import net.fernweh.plugin.api.ConnectorResult
import net.fernweh.plugin.api.ElevationGrid
import net.fernweh.plugin.api.PluginHost
import net.fernweh.plugin.api.PluginStorage
import net.fernweh.plugin.api.SnapshotPoint
import net.fernweh.plugin.api.TerrainNeed
import net.fernweh.plugin.api.TerrainResult
import net.ridgelight.core.dem.TileLevel
import net.ridgelight.core.dem.TilePlanner
import net.ridgelight.core.geo.LatLon
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.sinh

internal class MemoryStorage : PluginStorage {
    val values = mutableMapOf<Pair<String, String?>, String>()

    override suspend fun get(key: String, trailId: String?) = values[key to trailId]

    override suspend fun put(key: String, value: String?, trailId: String?) {
        if (value == null) values.remove(key to trailId) else values[key to trailId] = value
    }
}

/** A host whose terrain is [height] (metres at lat, lon), on the tiles the engine plans; small tiles keep tests quick. */
internal class FakeHost(
    private val height: (Double, Double) -> Double = { _, _ -> 500.0 },
    var missing: Int = 0,
    var offline: Boolean = false,
    private val size: Int = 64,
    override val language: String = "en",
) : PluginHost {
    override val storage = MemoryStorage()
    val asked = mutableListOf<List<TerrainNeed>>()
    val requests = mutableListOf<Pair<String, Map<String, String>>>()
    var answer: (String, Map<String, String>) -> ConnectorResult = { _, _ -> ConnectorResult.NoConsent }

    override suspend fun terrain(needs: List<TerrainNeed>, around: List<SnapshotPoint>, onProgress: (Int, Int) -> Unit): TerrainResult {
        asked += needs
        // Same reach as the needs, with tiles of [size] pixels.
        val levels = needs.map { TileLevel(it.zoom, it.radiusM, size) }
        val keys = TilePlanner.forRoute(around.map { LatLon(it.lat, it.lon) }, levels)
        onProgress(0, keys.size)
        val grids = keys.mapIndexed { i, k ->
            onProgress(i + 1, keys.size)
            val n = (1 shl k.z).toDouble()
            ElevationGrid(
                k.z, k.x, k.y, size,
                FloatArray(size * size) { p ->
                    val px = (k.x + (p % size + 0.5) / size) / n
                    val py = (k.y + (p / size + 0.5) / size) / n
                    val lat = atan(sinh(PI * (1 - 2 * py))) * 180 / PI
                    height(lat, px * 360 - 180).toFloat()
                },
            )
        }
        return TerrainResult(if (missing > 0) grids.drop(missing) else grids, missing, offline)
    }

    override suspend fun get(connectorId: String, path: String, query: Map<String, String>): ConnectorResult {
        requests += path to query
        return answer(path, query)
    }

    override fun log(message: String) = Unit
}

/** A straight 3 km trail heading east at about 46.6° N, a point every 50 m. */
internal fun straightTrail(lat: Double = 46.6, parts: Int = 1, gapM: Double = 0.0, points: Int = 60): net.fernweh.plugin.api.TrailSnapshot {
    val perPart = points / parts
    val points = mutableListOf<SnapshotPoint>()
    var distance = 0.0
    var lon = 7.9
    val metresPerDegree = 111_320 * kotlin.math.cos(lat * PI / 180)
    for (part in 0 until parts) {
        if (part > 0) lon += gapM / metresPerDegree
        repeat(perPart) { i ->
            if (i > 0) {
                lon += 50 / metresPerDegree
                distance += 50
            }
            points += SnapshotPoint(distance, lat, lon, 1_000.0, part)
        }
    }
    return net.fernweh.plugin.api.TrailSnapshot("t1", "Straight", points, 1.0)
}
