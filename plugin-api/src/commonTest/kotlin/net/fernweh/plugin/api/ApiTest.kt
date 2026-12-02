package net.fernweh.plugin.api

import kotlin.test.Test
import kotlin.test.assertEquals

class ApiTest {
    @Test
    fun textPicksTheLanguage() {
        val t = Text(en = "Sun", de = "Sonne")
        assertEquals("Sonne", t.inLanguage("de"))
        assertEquals("Sonne", t.inLanguage("de-CH"))
        assertEquals("Sun", t.inLanguage("en-GB"))
        assertEquals("Sun", t.inLanguage("fr"), "English for languages the app doesn't have")
    }

    @Test
    fun descriptorHoldsItsDeclarations() {
        val weather = Connector(
            "open-meteo",
            ConnectorKind.PublicApi("https://api.open-meteo.com", listOf("/v1/forecast")),
            setOf(DataCategory.COARSE_LOCATION),
            Trigger.USER,
            Text("Cloud forecast", "Wolkenprognose"),
        )
        val d = PluginDescriptor(
            "ridgelight", "1.0", PLUGIN_API_LEVEL, 1, 1, Text("Ridge Light", "Ridge Light"), Text("Sun", "Sonne"),
            listOf(Contribution.TrailAnalysis("sun", Text("Sun and shade", "Sonne und Schatten"))),
            listOf(weather),
            listOf(TerrainNeed(12, 3_600.0)),
        )
        assertEquals(1, d.contributions.single().version)
        assertEquals(512, d.terrainNeeds.single().tileSize)
        assertEquals(setOf(DataCategory.COARSE_LOCATION), d.connectors.single().dataCategories)
    }
}
