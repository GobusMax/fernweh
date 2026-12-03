package net.fernweh.ui.about

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One of the elevation datasets Mapterhorn's terrain is made from, to be credited. */
@Serializable
data class TerrainSource(val producer: String, val name: String, val license: String, val website: String)

@Serializable
private class TerrainSourceFile(val from: String, val fetched: String, val sources: List<TerrainSource>)

/** The bundled list (`files/mapterhorn-sources.json`, trimmed from Mapterhorn's `attribution.json`). */
fun readTerrainSources(json: String): List<TerrainSource> = lenient.decodeFromString<TerrainSourceFile>(json).sources

private val lenient = Json { ignoreUnknownKeys = true }
