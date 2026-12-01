package net.fernweh.ui.record

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the recording service reports: not running, or running and how the GPS is doing. */
enum class RecorderStatus { STOPPED, WAITING_FOR_FIX, RECORDING, GPS_LOST, LOCATION_OFF }

/**
 * The platform's side of recording (docs/plans/m1-step5-design.md): the foreground service and the
 * permissions only the platform can ask for. The database holds the recording; the service
 * follows it and reports its [status].
 */
interface RecorderHost {
    val status: StateFlow<RecorderStatus>

    /** Starts (or keeps) the recording service; only called while the app is on screen. */
    fun startService()

    fun notificationsAllowed(): Boolean

    /** Asks for the notification permission (Android 13+); true when allowed. */
    suspend fun askNotifications(): Boolean

    fun openLocationSettings()
}

/** Where there is no recording service (tests, desktop). */
object NoRecorder : RecorderHost {
    override val status: StateFlow<RecorderStatus> = MutableStateFlow(RecorderStatus.STOPPED)

    override fun startService() = Unit

    override fun notificationsAllowed() = true

    override suspend fun askNotifications() = true

    override fun openLocationSettings() = Unit
}
