package net.fernweh.maps

import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.currentCoroutineContext
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.map.MapState

/**
 * Moves the camera: eased, or at once when the phone asks for no animations. Compose runs with a
 * motion scale of 0 then ("Remove animations" on Android), and camera moves are launched from it.
 * Fitting [show] always jumps.
 */
internal suspend fun MapState.move(update: CameraUpdate) {
    if (reduceMotion()) setCameraPosition(jumpTarget(cameraPosition, update)) else animateCamera(update)
}

/** True when the phone asks for no animations: the coroutine's Compose motion scale is 0. */
internal suspend fun reduceMotion(): Boolean = currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f

/** Where [update] takes the camera from [position], keeping what it leaves out. */
internal fun jumpTarget(position: CameraPosition, update: CameraUpdate) = CameraPosition(
    center = update.center ?: position.center,
    zoom = update.zoom ?: position.zoom,
    bearing = update.bearing ?: position.bearing,
    pitch = update.pitch ?: position.pitch,
    padding = update.padding ?: position.padding,
)
