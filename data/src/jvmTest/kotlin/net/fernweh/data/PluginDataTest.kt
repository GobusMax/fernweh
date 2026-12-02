package net.fernweh.data

import androidx.room3.Room
import kotlinx.coroutines.test.runTest
import net.fernweh.core.id.HybridClock
import java.nio.file.Files
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class PluginDataTest {
    private val blobDir = Files.createTempDirectory("blobs").toFile()
    private val db = Room.inMemoryDatabaseBuilder<FernwehDatabase>().buildLibraryDatabase()
    private var time = 1_782_000_000_000L
    private val library = Library(db, platformBlobFiles(blobDir.path), HybridClock { time }, { time++ }, Random(7))
    private val data = PluginData(db) { time }

    @AfterTest
    fun close() {
        db.close()
        blobDir.deleteRecursively()
    }

    @Test
    fun valuesArePerPluginAndTrail() = runTest {
        data.put("ridgelight", "t1", "start", "09:00")
        data.put("ridgelight", null, "units", "metric")
        data.put("other", "t1", "start", "07:00")

        assertEquals("09:00", data.get("ridgelight", "t1", "start"))
        assertEquals("metric", data.get("ridgelight", null, "units"))
        assertEquals("07:00", data.get("other", "t1", "start"))
        assertNull(data.get("ridgelight", "t2", "start"))

        data.put("ridgelight", "t1", "start", "10:30")
        assertEquals("10:30", data.get("ridgelight", "t1", "start"), "replaced")
        data.put("ridgelight", "t1", "start", null)
        assertNull(data.get("ridgelight", "t1", "start"), "removed")
    }

    @Test
    fun deletingATrailDeletesItsPluginData() = runTest {
        val gpx = requireNotNull(javaClass.getResource("/gpx/rigi.gpx")).readBytes()
        val id = assertIs<ImportResult.Imported>(library.import(gpx, "rigi.gpx")).id
        data.put("ridgelight", id, "start", "09:00")
        data.put("ridgelight", null, "units", "metric")

        library.delete(id)

        assertNull(data.get("ridgelight", id, "start"))
        assertEquals("metric", data.get("ridgelight", null, "units"), "the plugin's own values stay")
    }
}
