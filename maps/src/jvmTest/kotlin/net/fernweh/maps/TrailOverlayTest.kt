package net.fernweh.maps

import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.fernweh.core.geo.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TrailOverlayTest {
    private val a = MapTrail("a", listOf(listOf(LatLon(46.6, 7.9), LatLon(46.61, 7.91))))
    private val b = MapTrail("b", listOf(listOf(LatLon(46.0, 7.0), LatLon(46.0, 7.01)), listOf(LatLon(46.1, 7.1), LatLon(46.1, 7.11))))

    @Test
    fun geoJsonHasOneFeaturePerTrailWithItsId() {
        val features = Json.parseToJsonElement(trailsGeoJson(listOf(a, b))).jsonObject["features"]!!.jsonArray
        assertEquals(listOf("a", "b"), features.map { it.jsonObject["properties"]!!.jsonObject["id"]!!.jsonPrimitive.content })
        val first = features[0].jsonObject["geometry"]!!.jsonObject
        assertEquals("MultiLineString", first["type"]!!.jsonPrimitive.content)
        // GeoJSON order: longitude first.
        assertEquals("7.9", first["coordinates"]!!.jsonArray[0].jsonArray[0].jsonArray[0].jsonPrimitive.content)
    }

    @Test
    fun separateLinesStaySeparate() {
        val geometry = Json.parseToJsonElement(trailsGeoJson(listOf(b))).jsonObject["features"]!!.jsonArray[0].jsonObject["geometry"]!!
        assertEquals(2, geometry.jsonObject["coordinates"]!!.jsonArray.size)
    }

    @Test
    fun distinctIdsKeepOrderAndDropDuplicates() {
        assertEquals(listOf("b", "a"), distinctTrailIds(listOf("b", null, "a", "b")))
    }

    @Test
    fun cursorPointIsLongitudeFirst() {
        assertEquals("""{"type":"Point","coordinates":[7.9,46.5]}""", pointGeoJson(LatLon(46.5, 7.9)))
    }

    @Test
    fun missingTilesOutlastStoredLoadsAndClearOnTheNetwork() = kotlinx.coroutines.test.runTest {
        val events = kotlinx.coroutines.flow.MutableSharedFlow<TileLoad>()
        val seen = mutableListOf<Boolean>()
        val job = launch { missingTiles(events, windowMs = 10_000).collect { seen += it } }
        testScheduler.runCurrent()
        events.emit(TileLoad.FAILED)
        events.emit(TileLoad.STORED)
        testScheduler.advanceTimeBy(5_000)
        assertEquals(true, seen.last(), "a stored tile does not mean the missing one arrived")
        testScheduler.advanceTimeBy(6_000)
        assertEquals(false, seen.last(), "no failures for a while: the banner goes")
        events.emit(TileLoad.FAILED)
        testScheduler.runCurrent()
        assertEquals(true, seen.last())
        events.emit(TileLoad.NETWORK)
        testScheduler.runCurrent()
        assertEquals(false, seen.last(), "tiles from the network: connected again")
        job.cancel()
    }

    @Test
    fun lakesOnlyNameAFrameWithoutSettlements() {
        val hamlet = PlaceCandidate("Bort", placeClass = "hamlet", distanceM = 2_000.0, water = false)
        val lake = PlaceCandidate("Bachalpsee", placeClass = "lake", distanceM = 100.0, water = true)
        assertEquals("Bort", pickPlace(listOf(lake, hamlet), nearest = false))
        assertEquals("Bort", pickPlace(listOf(lake, hamlet), nearest = true), "near a settlement, not a lake")
        assertEquals("Bachalpsee", pickPlace(listOf(lake), nearest = false))
    }

    @Test
    fun recordingTrackIsOneLinePerPart() {
        val json = recordingGeoJson(
            listOf(
                listOf(LatLon(46.0, 7.0), LatLon(46.001, 7.0)),
                listOf(LatLon(46.002, 7.0)),
                listOf(LatLon(46.003, 7.0), LatLon(46.004, 7.001)),
            ),
        )
        assertEquals(2, Regex("LineString").findAll(json).count(), "a part with one point can't be drawn yet")
        assertTrue(json.contains("[7.001,46.004]"), "longitude first")
    }
}
