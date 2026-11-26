package net.fernweh.app

import android.app.Application
import android.util.Log
import androidx.room3.Room
import net.fernweh.data.FernwehDatabase
import net.fernweh.ui.AppGraph
import java.io.File

class FernwehApplication : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        val version = packageManager.getPackageInfo(packageName, 0).versionName ?: "dev"
        File(filesDir, "tiles").mkdirs()
        val database = Room.databaseBuilder<FernwehDatabase>(this, getDatabasePath("library.db").path)
        graph = AppGraph(filesDir.path, version, database) { Log.w("FernwehNet", it) }
        graph.start()
    }
}
