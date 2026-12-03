package net.fernweh.ui

import kotlinx.coroutines.runBlocking
import net.fernweh.ui.about.TerrainSource
import net.fernweh.ui.about.byProducer
import net.fernweh.ui.about.readTerrainSources
import net.fernweh.ui.resources.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SourcesTest {
    @Test
    fun terrainSourcesAreBundled() = runBlocking {
        val sources = readTerrainSources(Res.readBytes("files/mapterhorn-sources.json").decodeToString())
        assertTrue(sources.size > 100, "Mapterhorn lists ${sources.size} sources")
        assertTrue(sources.all { it.producer.isNotBlank() && it.license.isNotBlank() && it.website.startsWith("http") })
        assertTrue(sources.any { "swisstopo" in it.producer }, "the Swiss terrain is credited")
        assertTrue(sources.zipWithNext().all { (a, b) -> a.producer.lowercase() <= b.producer.lowercase() }, "sorted by producer")
    }

    @Test
    fun aProducerIsListedOnce() {
        val a = TerrainSource("AHN.nl", "AHN5 5m", "CC BY 4.0", "https://www.ahn.nl/a")
        val b = TerrainSource("AHN.nl", "Bonaire", "CC BY 4.0", "https://www.ahn.nl/b")
        val c = TerrainSource("BEV", "ALS-DGM", "CC-BY-4.0", "https://www.bev.gv.at")
        assertEquals(listOf("AHN.nl" to listOf(a, b), "BEV" to listOf(c)), byProducer(listOf(a, c, b)))
    }
}
