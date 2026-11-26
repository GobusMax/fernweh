package net.fernweh.spikes.sqldelight

import android.util.Log
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.eygraber.sqldelight.androidx.driver.AndroidxSqliteDatabaseType
import com.eygraber.sqldelight.androidx.driver.AndroidxSqliteDriver
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class SqlDelightSpikeDeviceTest {
    @Test
    fun scenarioOnBundledSqlite() = runTest {
        val driver = AndroidxSqliteDriver(BundledSQLiteDriver(), AndroidxSqliteDatabaseType.Memory, SpikeDatabase.Schema)
        val f = runScenario(SpikeDatabase(driver))
        Log.i("Spike", "SQLDelight/Android: $f")
        assertEquals(listOf("b"), f.ftsPrefixHits)
        assertEquals(listOf(2L), f.bboxHits)
        assertEquals("42", f.json)
        driver.close()
    }
}
