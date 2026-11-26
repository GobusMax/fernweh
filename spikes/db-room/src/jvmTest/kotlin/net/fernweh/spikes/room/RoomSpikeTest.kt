package net.fernweh.spikes.room

import androidx.room3.Room
import androidx.room3.testing.MigrationTestHelper
import androidx.room3.useReaderConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals

class RoomSpikeTest {
    @Test
    fun scenarioOnBundledSqlite() = runTest {
        val db = Room.inMemoryDatabaseBuilder<SpikeDb>().setDriver(BundledSQLiteDriver()).addCallback(CREATE_EXTRAS).build()
        val f = runScenario(db)
        println("Room/JVM: $f")
        assertEquals(listOf("b"), f.ftsPrefixHits)
        assertEquals(listOf(2L), f.bboxHits)
        assertEquals("42", f.json)
        db.close()
    }

    @Test
    fun migrationOneToTwoKeepsDataAndAddsIndex() = runTest {
        val dir = Files.createTempDirectory("spike")
        val helper = MigrationTestHelper(
            schemaDirectoryPath = Paths.get("schemas"),
            databasePath = dir.resolve("m.db"),
            driver = BundledSQLiteDriver(),
            databaseClass = SpikeDb::class,
        )
        helper.createDatabase(1).apply {
            prepare("INSERT INTO trail (uuid, name, description, updatedAt) VALUES ('x', 'Eiger trail', 'North face views', 5)").use { it.step() }
            close()
        }
        helper.runMigrationsAndValidate(2, listOf(MIGRATION_1_2)).close()
        val db = Room.databaseBuilder<SpikeDb>(dir.resolve("m.db").toString()).setDriver(BundledSQLiteDriver())
            .addMigrations(MIGRATION_1_2).build()
        assertEquals(listOf("x"), db.trails().search("eiger").map { it.uuid })
        val rev = db.useReaderConnection { t -> t.usePrepared("SELECT rev FROM trail") { it.step(); it.getLong(0) } }
        assertEquals(1L, rev)
        db.close()
    }
}
