package net.fernweh.app

import android.app.Application
import android.util.Log
import androidx.room3.Room
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.fernweh.data.FernwehDatabase
import net.fernweh.ui.AppGraph
import java.io.File

class FernwehApplication : Application() {
    lateinit var graph: AppGraph
        private set
    lateinit var recorder: AndroidRecorderHost
        private set

    override fun onCreate() {
        super.onCreate()
        val version = packageManager.getPackageInfo(packageName, 0).versionName ?: "dev"
        File(filesDir, "tiles").mkdirs()
        moveStepOneTiles()
        val database = Room.databaseBuilder<FernwehDatabase>(this, getDatabasePath("library.db").path)
        recorder = AndroidRecorderHost(this)
        graph = AppGraph(
            filesDir.path,
            version,
            database,
            log = { Log.w("FernwehNet", it) },
            network = AndroidNetworkMonitor(this),
            recorder = recorder,
            languages = AndroidLanguages(this),
            libraries = ::readLibraryList,
        )
        graph.start()
    }

    /** The open-source libraries of this build, listed by the AboutLibraries Gradle plugin. */
    private suspend fun readLibraryList(): String = withContext(Dispatchers.IO) {
        resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use { it.readText() }
    }

    /**
     * The first test builds kept tiles in `files/tiles.db`. Moved to the current place when that is
     * still free (the store then lists them as one area); otherwise they are a stale copy and go.
     */
    private fun moveStepOneTiles() {
        val old = File(filesDir, "tiles.db")
        if (!old.exists()) return
        val current = File(filesDir, "tiles/tiles.db")
        val move = !current.exists()
        for (suffix in listOf("", "-wal", "-shm")) {
            val from = File(old.path + suffix)
            if (from.exists() && !(move && from.renameTo(File(current.path + suffix)))) from.delete()
        }
    }
}
