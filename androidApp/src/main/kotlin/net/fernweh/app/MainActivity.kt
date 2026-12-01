package net.fernweh.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.fernweh.ui.App

class MainActivity : ComponentActivity() {
    private lateinit var files: AndroidFiles
    private var notificationAnswer: CompletableDeferred<Boolean>? = null
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationAnswer?.complete(it)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        files = AndroidFiles(this)
        val app = application as FernwehApplication
        // Asking for notifications needs an activity; the recording flow borrows this one while shown.
        app.recorder.askNotificationsWith = {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                true
            } else {
                CompletableDeferred<Boolean>().also {
                    notificationAnswer = it
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }.await()
            }
        }
        val graph = app.graph
        setContent { App(graph, files) }
        // Not again after a configuration change: the same intent would be delivered once more.
        if (savedInstanceState == null) importShared(intent)
    }

    override fun onDestroy() {
        val app = application as FernwehApplication
        app.recorder.askNotificationsWith = null
        notificationAnswer?.complete(app.recorder.notificationsAllowed())
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        importShared(intent)
    }

    /** GPX files opened with or shared to Fernweh from other apps. */
    private fun importShared(intent: Intent?) {
        val uris = when (intent?.action) {
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            Intent.ACTION_SEND -> listOfNotNull(intent.stream())
            Intent.ACTION_SEND_MULTIPLE -> intent.streams()
            else -> emptyList()
        }
        if (uris.isEmpty()) return
        val graph = (application as FernwehApplication).graph
        lifecycleScope.launch {
            val picked = withContext(Dispatchers.IO) { uris.map { files.read(it) } }
            graph.inbox.import(picked.map { it.name to it.bytes })
        }
    }

    private fun Intent.stream(): Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
    } else {
        @Suppress("DEPRECATION") getParcelableExtra(Intent.EXTRA_STREAM)
    }

    private fun Intent.streams(): List<Uri> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
    } else {
        @Suppress("DEPRECATION") getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
    }
}
