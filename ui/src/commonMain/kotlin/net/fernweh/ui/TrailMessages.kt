package net.fernweh.ui

import androidx.compose.material3.SnackbarDuration
import net.fernweh.ui.resources.Res
import net.fernweh.ui.resources.nothing_left
import net.fernweh.ui.resources.offline_maps
import net.fernweh.ui.resources.offline_started
import net.fernweh.ui.resources.trail_deleted
import net.fernweh.ui.resources.trail_too_large
import net.fernweh.ui.resources.turn_off
import net.fernweh.ui.resources.unnamed
import net.fernweh.ui.resources.work_offline_on
import org.jetbrains.compose.resources.getString

/** The snackbar text for a trail message. */
suspend fun TrailMessage.text(): String = when (this) {
    TrailMessage.NothingLeftToShare -> getString(Res.string.nothing_left)
    is TrailMessage.OfflineStarted -> getString(Res.string.offline_started, name)
    is TrailMessage.TooLargeForOffline -> getString(Res.string.trail_too_large, sizeTextNow(approxBytes))
    TrailMessage.WorkOfflineOn -> getString(Res.string.work_offline_on)
    is TrailMessage.Deleted -> getString(Res.string.trail_deleted, name.ifBlank { getString(Res.string.unnamed) })
}

/** The snackbar's action, if the message has one: show the offline maps, or turn "Work offline" off. */
suspend fun TrailMessage.actionLabel(): String? = when (this) {
    is TrailMessage.OfflineStarted -> getString(Res.string.offline_maps)
    TrailMessage.WorkOfflineOn -> getString(Res.string.turn_off)
    else -> null
}

/**
 * How long a message stays: one with an action waits for the user (it is their way out); one
 * without stays 10 s. Both can be closed.
 */
fun timingFor(action: String?): SnackbarDuration = if (action == null) SnackbarDuration.Long else SnackbarDuration.Indefinite
