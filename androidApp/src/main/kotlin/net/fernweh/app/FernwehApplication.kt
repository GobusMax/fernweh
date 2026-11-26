package net.fernweh.app

import android.app.Application
import android.util.Log
import net.fernweh.ui.AppGraph

class FernwehApplication : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        val version = packageManager.getPackageInfo(packageName, 0).versionName ?: "dev"
        graph = AppGraph(filesDir.path, version) { Log.w("FernwehNet", it) }
        graph.start()
    }
}
