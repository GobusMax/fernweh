package net.fernweh.plugin.host

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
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
}
