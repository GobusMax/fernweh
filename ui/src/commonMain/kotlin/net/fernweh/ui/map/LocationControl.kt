package net.fernweh.ui.map

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import net.fernweh.maps.YouAreHere.Permission

/** Follow-me: off, following with north up, following in the user's direction. */
enum class Follow { OFF, NORTH_UP, HEADING }

/**
 * Follow-me and the location dot (docs/plans/m1-step4-design.md): permission is asked only when
 * the button is tapped, with the reason first; a refusal ends follow-me; a refusal for good points
 * to the app's settings. Tracking ([locating]) runs only while the user wants the dot: panning ends
 * following but keeps the dot; turning follow-me off with the button stops tracking.
 */
@Stable
class LocationControl {
    var follow by mutableStateOf(Follow.OFF)
        private set
    var locating by mutableStateOf(false)
        private set
    var asking by mutableStateOf(false)

    /**
     * Whether follow-me may turn the map to the user's direction; false when the user keeps north
     * up (two-finger turning off). Switching it off while heading leaves the map north up.
     */
    var headingAllowed: Boolean = true
        set(value) {
            field = value
            if (!value && follow == Follow.HEADING) follow = Follow.NORTH_UP
        }

    /** The system was asked and has not answered yet. */
    var awaitingAnswer by mutableStateOf(false)
        private set

    /** The location button: cycles off → north up → heading (when [headingAllowed]) → off once allowed. */
    fun tap(permission: Permission, onDeniedForGood: () -> Unit) {
        when (permission) {
            Permission.GRANTED -> {
                follow = when (follow) {
                    Follow.OFF -> Follow.NORTH_UP
                    Follow.NORTH_UP -> if (headingAllowed) Follow.HEADING else Follow.OFF
                    Follow.HEADING -> Follow.OFF
                }
                locating = follow != Follow.OFF
            }
            Permission.UNKNOWN -> asking = true
            Permission.DENIED -> onDeniedForGood()
        }
    }

    /** The user agreed to the reason; the caller now asks the system. */
    fun agreed() {
        asking = false
        locating = true
        follow = Follow.NORTH_UP
        awaitingAnswer = true
    }

    /** The system dialog has closed with [permission]: anything but "allowed" ends follow-me. */
    fun answered(permission: Permission) {
        awaitingAnswer = false
        if (permission != Permission.GRANTED) stop()
    }

    /** A recording started (with precise location allowed): show the dot and follow, north up. */
    fun followForRecording() {
        locating = true
        follow = Follow.NORTH_UP
    }

    /** The user moved the map: following ends, the dot stays. */
    fun panned() {
        follow = Follow.OFF
    }

    fun stop() {
        follow = Follow.OFF
        locating = false
        awaitingAnswer = false
    }
}
