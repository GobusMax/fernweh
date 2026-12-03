package net.fernweh.maps

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.fernweh.maps.resources.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LabelScaleTest {
    private fun layer(id: String, type: String, layout: String) = """{"id":"$id","type":"$type","layout":$layout}"""

    private fun style(vararg layers: String) = """{"version":8,"sources":{},"layers":[${layers.joinToString(",")}]}"""

    private fun layout(json: String, id: String): JsonObject =
        Json.parseToJsonElement(json).jsonObject["layers"]!!.jsonArray.first { it.jsonObject["id"]!!.jsonPrimitive.content == id }
            .jsonObject["layout"]!!.jsonObject

    private fun json(s: String): JsonElement = Json.parseToJsonElement(s)

    @Test
    fun onlyLabelSizesGrow() {
        val input = style(
            layer("plain", "symbol", """{"text-size":12,"text-font":["Noto Sans Regular"],"icon-size":1}"""),
            layer("curve", "symbol", """{"text-size":["interpolate",["exponential",1.2],["zoom"],7,10,11,12]}"""),
            layer("steps", "symbol", """{"text-size":["step",["zoom"],10,12,14]}"""),
            layer("stops", "symbol", """{"text-size":{"base":1.2,"stops":[[8,9],[12,10]]}}"""),
            layer("line", "line", """{"line-join":"round"}"""),
        )
        val out = scaleLabels(input, 2.0)
        assertEquals(json("24.0"), layout(out, "plain")["text-size"])
        assertEquals(json("""["Noto Sans Regular"]"""), layout(out, "plain")["text-font"], "other properties stay")
        assertEquals(json("1"), layout(out, "plain")["icon-size"], "icons keep their size")
        assertEquals(json("""["interpolate",["exponential",1.2],["zoom"],7,20.0,11,24.0]"""), layout(out, "curve")["text-size"])
        assertEquals(json("""["step",["zoom"],20.0,12,28.0]"""), layout(out, "steps")["text-size"])
        assertEquals(json("""{"base":1.2,"stops":[[8,18.0],[12,20.0]]}"""), layout(out, "stops")["text-size"])
        assertEquals(json("""{"line-join":"round"}"""), layout(out, "line").let { it as JsonElement })
    }

    @Test
    fun factorOneKeepsTheStyle() {
        val input = style(layer("plain", "symbol", """{"text-size":12}"""))
        assertEquals(input, scaleLabels(input, 1.0))
    }

    @Test
    fun theBundledStyleStaysReadable() = runBlocking {
        val liberty = Res.readBytes("files/styles/liberty.json").decodeToString()
        val scaled = Json.parseToJsonElement(scaleLabels(liberty, 1.5)).jsonObject["layers"]!!.jsonArray
        val original = Json.parseToJsonElement(liberty).jsonObject["layers"]!!.jsonArray
        var labels = 0
        for ((before, after) in original.zip(scaled)) {
            val size = before.jsonObject["layout"]?.jsonObject?.get("text-size") ?: continue
            val grown = after.jsonObject["layout"]!!.jsonObject["text-size"]!!
            labels++
            val first = if (size is JsonArray) size.last() else size
            val firstGrown = if (grown is JsonArray) grown.last() else grown
            assertEquals(first.jsonPrimitive.content.toDouble() * 1.5, firstGrown.jsonPrimitive.content.toDouble(), 1e-9)
        }
        assertTrue(labels > 20, "Liberty has $labels labelled layers")
    }
}
