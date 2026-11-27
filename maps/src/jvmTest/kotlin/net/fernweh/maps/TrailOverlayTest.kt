package net.fernweh.maps

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.fernweh.core.geo.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
