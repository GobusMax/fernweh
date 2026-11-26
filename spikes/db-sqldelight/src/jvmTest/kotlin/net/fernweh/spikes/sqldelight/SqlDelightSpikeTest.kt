package net.fernweh.spikes.sqldelight

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import com.eygraber.sqldelight.androidx.driver.AndroidxSqliteDatabaseType
import com.eygraber.sqldelight.androidx.driver.AndroidxSqliteDriver
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class SqlDelightSpikeTest {
    @Test
    fun scenarioOnBundledSqlite() = runTest {
        val driver = AndroidxSqliteDriver(BundledSQLiteDriver(), AndroidxSqliteDatabaseType.Memory, SpikeDatabase.Schema)
        val f = runScenario(SpikeDatabase(driver))
        println("SQLDelight/JVM: $f")
        assertEquals(listOf("b"), f.ftsPrefixHits)
        assertEquals(listOf(2L), f.bboxHits)
        assertEquals("42", f.json)
        driver.close()
    }

    @Test
    fun migrationOneToTwoKeepsDataAndAddsIndex() = runTest {
        val file = File(Files.createTempDirectory("spike").toFile(), "m.db")
        // A version-1 database, as an older app version would have left it.
        BundledSQLiteDriver().open(file.path).apply {
            execSQL("CREATE TABLE trail (id INTEGER PRIMARY KEY AUTOINCREMENT, uuid TEXT NOT NULL UNIQUE, name TEXT NOT NULL, description TEXT NOT NULL, updatedAt INTEGER NOT NULL, deletedAt INTEGER)")
            execSQL("CREATE VIRTUAL TABLE trail_fts USING fts5(name, description, content='trail', content_rowid='id', tokenize='unicode61')")
            execSQL("CREATE TRIGGER trail_fts_insert AFTER INSERT ON trail BEGIN INSERT INTO trail_fts(rowid, name, description) VALUES (new.id, new.name, new.description); END")
            execSQL("CREATE TRIGGER trail_fts_delete AFTER DELETE ON trail BEGIN INSERT INTO trail_fts(trail_fts, rowid, name, description) VALUES ('delete', old.id, old.name, old.description); END")
            execSQL("INSERT INTO trail (uuid, name, description, updatedAt) VALUES ('x', 'Eiger trail', 'North face views', 5)")
            execSQL("PRAGMA user_version = 1")
            close()
        }
        val driver = AndroidxSqliteDriver(BundledSQLiteDriver(), AndroidxSqliteDatabaseType.File(file.path), SpikeDatabase.Schema)
        val db = SpikeDatabase(driver)
        assertEquals(listOf("x"), db.trailQueries.search("eiger").awaitAsList().map { it.uuid })
        assertEquals(1L, db.trailQueries.revOf("x").awaitAsOne())
        assertEquals(emptyList(), db.trailQueries.boxesIn("0", "1", "0", "1").awaitAsList())
        driver.close()
    }
}
