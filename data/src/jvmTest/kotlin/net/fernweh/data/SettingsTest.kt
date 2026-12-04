package net.fernweh.data

import androidx.room3.Room
import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import net.fernweh.core.pace.Pace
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
        assertEquals(Pace.SIGNPOSTS, settings.pace.first())
        settings.setPace(PacePreset.RELAXED.pace)
        assertEquals(PacePreset.RELAXED.pace, settings.pace.first())
    }

    @Test
    fun unknownPaceFallsBackToSignposts() = runTest {
        db.settings().put(SettingEntity("pace", "WARP"))
        assertEquals(Pace.SIGNPOSTS, settings.pace.first())
    }

    @Test
    fun mapViewRoundTrips() = runTest {
        assertNull(settings.mapView())
        settings.setMapView(SavedView(46.593, 7.908, 12.5))
        assertEquals(SavedView(46.593, 7.908, 12.5), settings.mapView())
    }

    @Test
    fun migratesVersionTwoAddingAnEmptyTrailPace() = runTest {
        migrations.createDatabase(2).apply {
            execSQL(
                "INSERT INTO trail (id, uuid, kind, origin, name, description, edited, created_at, updated_at, rev, " +
                    "distance_m, point_count) VALUES (1, 'u-1', 'TRACK', 'IMPORT', 'Kept', '', 0, 0, 0, 1, 1000.0, 2)",
            )
            close()
        }
        val migrated = migrations.runMigrationsAndValidate(3)
        val pace = migrated.prepare("SELECT name, pace FROM trail WHERE id = 1").use { st ->
            st.step()
            assertEquals("Kept", st.getText(0))
            st.isNull(1)
        }
        kotlin.test.assertTrue(pace, "existing trails use the default pace")
        migrated.close()
    }

    @Test
    fun mapTurningDefaultsToEasyAndPersists() = runTest {
        assertEquals(MapTurning.DEFAULT, settings.mapTurning.first())
        assertEquals(MapTurning(on = true, startDegrees = 3.0), MapTurning.DEFAULT, "MapLibre's own behaviour")
        settings.setMapTurning(MapTurning(on = false, startDegrees = 12.0))
        assertEquals(MapTurning(on = false, startDegrees = 12.0), Settings(db).mapTurning.first(), "the angle stays while off")
        settings.setMapTurning(MapTurning(on = true, startDegrees = 99.0))
        assertEquals(MapTurning(on = true, startDegrees = 30.0), settings.mapTurning.first(), "angles stay within 3° to 30°")
    }

    @Test
    fun oldTurningChoicesReadAsBefore() = runTest {
        val read = mapOf(
            "OFF" to MapTurning(false, 3.0),
            "CLEAR_TWIST" to MapTurning(true, 25.0),
            "EASY" to MapTurning(true, 3.0),
            "off:12.0" to MapTurning(false, 12.0),
            "SIDEWAYS" to MapTurning.DEFAULT,
            "on:x" to MapTurning.DEFAULT,
        )
        for ((stored, turning) in read) {
            db.settings().put(SettingEntity("map.turning", stored))
            assertEquals(turning, settings.mapTurning.first(), stored)
        }
    }

    @Test
    fun migratesVersionThreeAddingRecordingTables() = runTest {
        migrations.createDatabase(3).apply {
            execSQL(
                "INSERT INTO trail (id, uuid, kind, origin, name, description, edited, created_at, updated_at, rev, " +
                    "distance_m, point_count) VALUES (1, 'u-1', 'TRACK', 'IMPORT', 'Kept', '', 0, 0, 0, 1, 1000.0, 2)",
            )
            close()
        }
        val migrated = migrations.runMigrationsAndValidate(4)
        val recordings = migrated.prepare("SELECT COUNT(*) FROM recording").use { st -> st.step(); st.getLong(0) }
        val points = migrated.prepare("SELECT COUNT(*) FROM recording_point").use { st -> st.step(); st.getLong(0) }
        assertEquals(0L, recordings + points)
        migrated.close()
    }

    @Test
    fun paceKeepsAnyFactorAndReadsOldPresets() = runTest {
        settings.setPace(Pace(1.15))
        assertEquals(Pace(1.15), Settings(db).pace.first())
        db.settings().put(SettingEntity("pace", "LEISURELY"))
        assertEquals(Pace(1.4), settings.pace.first(), "a preset saved by an older version")
    }

    @Test
    fun pluginsTurnedOffAreRemembered() = runTest {
        assertEquals(true, settings.pluginOn("ridgelight"), "plugins are on until turned off")
        settings.setPluginOn("ridgelight", false)
        assertEquals(false, Settings(db).pluginOn("ridgelight"))
        assertEquals(true, settings.pluginOn("ridge.light"), "ids don't share keys")
        settings.setPluginOn("ridgelight", true)
        assertEquals(true, settings.pluginOn("ridgelight"))
    }

    @Test
    fun highContrastLinesAreRemembered() = runTest {
        assertEquals(false, settings.highContrastLines.first(), "off until the user turns them on")
        settings.setHighContrastLines(true)
        assertEquals(true, Settings(db).highContrastLines.first())
        settings.setHighContrastLines(false)
        assertEquals(false, settings.highContrastLines.first())
    }

    @Test
    fun workOfflineIsRemembered() = runTest {
        assertEquals(false, settings.workOffline(), "online until the user turns it on")
        settings.setWorkOffline(true)
        assertEquals(true, Settings(db).workOffline())
        settings.setWorkOffline(false)
        assertEquals(false, Settings(db).workOffline())
    }

    @Test
    fun consentCanBeWatched() = runTest {
        assertEquals(false, settings.consentFlow("ridgelight", "open-meteo").first())
        settings.setConsent("ridgelight", "open-meteo", true)
        assertEquals(true, settings.consentFlow("ridgelight", "open-meteo").first())
        assertEquals(false, settings.consentFlow("ridgelight", "other").first())
    }

    @Test
    fun consentIsOffUntilGrantedAndCanBeRevoked() = runTest {
        val settings = Settings(db)
        assertEquals(false, settings.consent("ridgelight", "open-meteo"))
        settings.setConsent("ridgelight", "open-meteo", true)
        assertEquals(true, settings.consent("ridgelight", "open-meteo"))
        assertEquals(false, settings.consent("ridgelight", "other"), "per connector")
        settings.setConsent("ridgelight", "open-meteo", false)
        assertEquals(false, settings.consent("ridgelight", "open-meteo"))
    }

    @Test
    fun consentIsForExactlyThatPluginAndConnector() = runTest {
        val settings = Settings(db)
        settings.setConsent("a.b", "c", true)
        assertEquals(false, settings.consent("a", "b.c"))
        assertEquals(true, settings.consent("a.b", "c"))
    }
}
