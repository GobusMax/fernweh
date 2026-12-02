package net.fernweh.app

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import net.fernweh.ui.record.RecorderHost
import net.fernweh.ui.record.RecorderStatus

/**
 * The app's recording service and the permissions around it (docs/plans/m1-step5-design.md).
 * The service reports its [status]; the activity lends [askNotificationsWith] while it is shown.
 */
class AndroidRecorderHost(private val app: Application) : RecorderHost {
    override val status = MutableStateFlow(RecorderStatus.STOPPED)

    /** The activity's way to ask for the notification permission; null while no activity is shown. */
    var askNotificationsWith: (suspend () -> Boolean)? = null

    /** Without location permission Android refuses a location service (and would end the app): say so instead. */
    override fun startService() {
        val allowed = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!allowed) {
            status.value = RecorderStatus.LOCATION_OFF
            return
        }
        ContextCompat.startForegroundService(app, Intent(app, RecordingService::class.java))
    }

    override fun notificationsAllowed(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    override suspend fun askNotifications(): Boolean = askNotificationsWith?.invoke() ?: notificationsAllowed()

    override fun openLocationSettings() {
        app.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
