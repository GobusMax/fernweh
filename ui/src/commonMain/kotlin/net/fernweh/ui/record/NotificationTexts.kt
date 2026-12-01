package net.fernweh.ui.record

import net.fernweh.ui.Formats
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.distance_km
import net.fernweh.ui.resources.notification_channel
import net.fernweh.ui.resources.pause
import net.fernweh.ui.resources.recording_paused
import net.fernweh.ui.resources.recording_running
import net.fernweh.ui.resources.resume
import org.jetbrains.compose.resources.getString

/** The recording notification's texts, from the app's strings (the service has no composition). */
data class NotificationTexts(
    val channel: String,
    val recording: String,
    val paused: String,
    val pause: String,
    val resume: String,
    private val km: String,
) {
    fun distance(metres: Double): String = km.replace("%1\$s", Formats.decimal(metres / METRES_PER_KM, 1))
}

suspend fun notificationTexts(): NotificationTexts = NotificationTexts(
    channel = getString(Res.string.notification_channel),
    recording = getString(Res.string.recording_running),
    paused = getString(Res.string.recording_paused),
    pause = getString(Res.string.pause),
    resume = getString(Res.string.resume),
    km = getString(Res.string.distance_km),
)

private const val METRES_PER_KM = 1000.0
