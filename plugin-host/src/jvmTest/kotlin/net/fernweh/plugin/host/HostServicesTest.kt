package net.fernweh.plugin.host

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class HostServicesTest {
    @Test
    fun storageIsPerPluginAndTrail() = runTest {
        val data = MemoryPluginData()
        val a = PluginStorageFor("a", data)
        val b = PluginStorageFor("b", data)

        a.put("start", "09:00", trailId = "t1")
        a.put("start", "10:00", trailId = "t2")
        a.put("start", "08:00")

        assertEquals("09:00", a.get("start", "t1"))
        assertEquals("10:00", a.get("start", "t2"))
        assertEquals("08:00", a.get("start"))
        assertNull(b.get("start", "t1"), "another plugin doesn't see it")

        a.put("start", null, trailId = "t1")
        assertNull(a.get("start", "t1"))
    }

    @Test
    fun theHostsOwnValuesAreOutOfThePluginsReach() = runTest {
        val data = MemoryPluginData()
        val plans = PluginPlans(data)
        plans.set("a", "t1", mapOf("start" to "9"))
        val a = PluginStorageFor("a", data)

        assertFailsWith<IllegalArgumentException> { a.put("host.plan", "x", trailId = "t1") }
        assertFailsWith<IllegalArgumentException> { a.get("host.plan", trailId = "t1") }
        assertEquals(mapOf("start" to "9"), plans.get("a", "t1"))
    }
}

class PluginHostForTest {
    @Test
    fun undeclaredTerrainNeedsAreIgnored() = kotlinx.coroutines.test.runTest {
        val declared = net.fernweh.plugin.api.TerrainNeed(12, 3_600.0)
        val plugin = descriptor().copy(terrainNeeds = listOf(declared))
        val asked = mutableListOf<TerrainKey>()
        val tiles = object : TerrainTiles {
            override suspend fun stored(key: TerrainKey): ByteArray? = null

            override suspend fun download(key: TerrainKey): TileDownload {
                asked += key
                return TileDownload.NotThere
            }
        }
        val gateway = net.fernweh.net.Gateway("Fernweh-Android/test", emptyList())
        val host = PluginHostFor(plugin, "en", MemoryPluginData(), TerrainService(tiles), Connectors(gateway, MemoryConsents())) {}
        val around = listOf(net.fernweh.plugin.api.SnapshotPoint(0.0, 47.0567, 8.4853, null, 0))

        host.terrain(listOf(declared, net.fernweh.plugin.api.TerrainNeed(8, 500_000.0)), around) { _, _ -> }

        assertEquals(TerrainPlanner.tiles(listOf(declared), around), asked.toSet())
    }
}

class PluginPlansTest {
    @Test
    fun planIsSavedPerTrail() = kotlinx.coroutines.test.runTest {
        val data = MemoryPluginData()
        val plans = PluginPlans(data)
        assertNull(plans.get("ridgelight", "t1"), "never analysed")

        plans.set("ridgelight", "t1", emptyMap())
        assertEquals(emptyMap(), plans.get("ridgelight", "t1"), "analysed with the defaults")

        val tricky = mapOf("start" to "1782000000000", "note" to "a=b\nc%d", "" to "empty key")
        plans.set("ridgelight", "t2", tricky)
        assertEquals(tricky, plans.get("ridgelight", "t2"))
        assertEquals(emptyMap(), plans.get("ridgelight", "t1"), "per trail")
        assertNull(plans.get("other", "t2"), "per plugin")
    }

    @Test
    fun aDamagedPlanKeepsWhatCanBeRead() = kotlinx.coroutines.test.runTest {
        val data = MemoryPluginData()
        data.put("ridgelight", "t1", "host.plan", "start=9\ngarbage\nclouds=true")
        assertEquals(mapOf("start" to "9", "clouds" to "true"), PluginPlans(data).get("ridgelight", "t1"))
    }
}
