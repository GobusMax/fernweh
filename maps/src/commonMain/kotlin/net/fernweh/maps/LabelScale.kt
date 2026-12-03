package net.fernweh.maps

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * [styleJson] with every label's `text-size` times [factor], so the map's labels follow the phone's
 * text size (MapLibre ignores it, maplibre-native #3057). Only sizes change: in zoom curves
 * (`interpolate`, `step`, legacy `stops`) the outputs are scaled and the zooms kept, which keeps
 * the style valid ("zoom" may only be the input of a top-level curve).
 */
fun scaleLabels(styleJson: String, factor: Double): String {
    if (factor == 1.0) return styleJson
    val style = Json.parseToJsonElement(styleJson).jsonObject
    val layers = style["layers"]?.jsonArray ?: return styleJson
    val scaled = JsonArray(
        layers.map { layer ->
            val o = layer.jsonObject
            val layout = o["layout"] as? JsonObject
            val size = layout?.get(TEXT_SIZE)
            if (size == null || (o["type"] as? JsonPrimitive)?.contentOrNull != "symbol") {
                layer
            } else {
                JsonObject(o + ("layout" to JsonObject(layout + (TEXT_SIZE to scaleSize(size, factor)))))
            }
        },
    )
    return JsonObject(style + ("layers" to scaled)).toString()
}

private fun scaleSize(size: JsonElement, factor: Double): JsonElement = when (size) {
    is JsonPrimitive -> size.doubleOrNull?.let { JsonPrimitive(it * factor) } ?: size
    is JsonObject -> scaleStops(size, factor)
    is JsonArray -> scaleExpression(size, factor)
}

/** A legacy function: `{"stops": [[zoom, size], …]}`. */
private fun scaleStops(function: JsonObject, factor: Double): JsonElement {
    val stops = function["stops"] ?: return function
    val grown = JsonArray(stops.jsonArray.map { stop -> stop.jsonArray.let { JsonArray(listOf(it[0], scaleSize(it[1], factor))) } })
    return JsonObject(function + ("stops" to grown))
}

private fun scaleExpression(expression: JsonArray, factor: Double): JsonElement {
    // ["interpolate", type, input, z1, v1, …] has its outputs at even places from 4; ["step", input, v0, z1, v1, …] from 2.
    val firstOutput = when ((expression.firstOrNull() as? JsonPrimitive)?.contentOrNull) {
        "interpolate" -> INTERPOLATE_FIRST_OUTPUT
        "step" -> STEP_FIRST_OUTPUT
        else -> return JsonArray(listOf(JsonPrimitive("*"), expression, JsonPrimitive(factor)))
    }
    return JsonArray(expression.mapIndexed { i, e -> if (i >= firstOutput && i % 2 == 0) scaleSize(e, factor) else e })
}

private const val TEXT_SIZE = "text-size"
private const val INTERPOLATE_FIRST_OUTPUT = 4
private const val STEP_FIRST_OUTPUT = 2
