package net.fernweh.data

import androidx.room3.Room
import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import net.fernweh.core.pace.PacePreset
import org.junit.Rule
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SettingsTest {
    private val dbFile: Path = Files.createTempDirectory("settings").resolve("library.db")

    @get:Rule
    val migrations = MigrationTestHelper(
        schemaDirectoryPath = Path.of("schemas"),
        databasePath = dbFile,
        driver = BundledSQLiteDriver(),
        databaseClass = FernwehDatabase::class,
    )

    private val db = Room.inMemoryDatabaseBuilder<FernwehDatabase>().buildLibraryDatabase()
    private val settings = Settings(db)

    @AfterTest
    fun close() = db.close()

    @Test
    fun migratesVersionOneKeepingTrails() = runTest {
        migrations.createDatabase(1).apply {
            execSQL(
                "INSERT INTO trail (id, uuid, kind, origin, name, description, edited, created_at, updated_at, rev, " +
                    "distance_m, point_count) VALUES (1, 'u-1', 'TRACK', 'IMPORT', 'Kept', '', 0, 0, 0, 1, 1000.0, 2)",
            )
            close()
        }
        val migrated = migrations.runMigrationsAndValidate(2)
        val name = migrated.prepare("SELECT name FROM trail WHERE id = 1").use { st -> st.step(); st.getText(0) }
        assertEquals("Kept", name)
        migrated.close()
    }

    @Test
    fun paceDefaultsToSignpostsAndPersists() = runTest {
        assertEquals(PacePreset.SIGNPOSTS, settings.pace.first())
        settings.setPace(PacePreset.RELAXED)
        assertEquals(PacePreset.RELAXED, settings.pace.first())
    }

    @Test
    fun unknownPaceFallsBackToSignposts() = runTest {
        db.settings().put(SettingEntity("pace", "WARP"))
        assertEquals(PacePreset.SIGNPOSTS, settings.pace.first())
    }

    @Test
    fun mapViewRoundTrips() = runTest {
        assertNull(settings.mapView())
        settings.setMapView(SavedView(46.593, 7.908, 12.5))
        assertEquals(SavedView(46.593, 7.908, 12.5), settings.mapView())
    }
}
