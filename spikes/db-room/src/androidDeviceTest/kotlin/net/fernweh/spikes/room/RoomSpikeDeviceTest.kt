package net.fernweh.spikes.room

import android.util.Log
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class RoomSpikeDeviceTest {
    @Test
    fun scenarioOnBundledSqlite() = runTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder<SpikeDb>(context).setDriver(BundledSQLiteDriver()).addCallback(CREATE_EXTRAS).build()
        val f = runScenario(db)
        Log.i("Spike", "Room/Android: $f")
        assertEquals(listOf("b"), f.ftsPrefixHits)
        assertEquals(listOf(2L), f.bboxHits)
        assertEquals("42", f.json)
        db.close()
    }
}
