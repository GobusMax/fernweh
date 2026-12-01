package net.fernweh.maps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import org.maplibre.compose.location.LocationAccuracyAuthorization
import org.maplibre.compose.location.LocationPermission
import org.maplibre.compose.location.LocationState
import org.maplibre.compose.location.SystemSettingsLauncher
import org.maplibre.compose.location.mostAccurateBearing
import org.maplibre.compose.location.rememberDefaultHeadingProvider
import org.maplibre.compose.location.rememberLocationState
import org.maplibre.compose.location.rememberSystemSettingsLauncher
import org.maplibre.spatialk.units.Bearing
import org.maplibre.spatialk.units.RotationUnit

/**
 * The user's position from the platform's location services (no Google Play services), for the
 * dot on the map and follow mode. It never leaves the phone. Tracking runs only while asked for.
 */
@Stable
class YouAreHere internal constructor(private val location: LocationState, private val settings: SystemSettingsLauncher) {
    /** A position, and the direction the user faces or moves (compass when slow, GPS course when moving). */
    data class Fix(val lat: Double, val lon: Double, val bearing: Double?)

    enum class Permission { GRANTED, DENIED, UNKNOWN }

    val fix: Fix?
        get() = location.lastLocation?.let { m ->
            Fix(m.position.latitude, m.position.longitude, location.mostAccurateBearing()?.let(::degrees))
        }

    val permission: Permission get() = permissionOf(location.permission)

    /** Allowed to use the precise location (recording needs it; approximate is kilometres off). */
    val precise: Boolean get() = preciseOf(location.permission)

    fun requestPermission() = location.requestPermission()

    /** Opens the app's system settings (to allow location after refusing); false if not possible. */
    fun openSettings(): Boolean = settings.canOpenApplicationSettings && settings.openApplicationSettings()

    private fun degrees(b: Bearing): Double = Bearing.North.clockwiseRotationTo(b).toDouble(DEGREES)

    private companion object {
        val DEGREES = RotationUnit(1.0, "°")
    }
}

/** The user's position, tracked only while [active] (the map is shown and follow or the dot is wanted). */
@Composable
fun rememberYouAreHere(active: Boolean): YouAreHere {
    val location = rememberLocationState(headingProvider = rememberDefaultHeadingProvider(), enabled = active)
    val settings = rememberSystemSettingsLauncher()
    return remember(location, settings) { YouAreHere(location, settings) }
}

internal fun preciseOf(permission: LocationPermission): Boolean =
    permission is LocationPermission.Granted && permission.accuracy == LocationAccuracyAuthorization.Precise

/**
 * Android reports "not granted" before the app has ever asked, too; only when it may not ask
 * again ([LocationPermission.NotGranted.canRequest] false) is it a refusal that needs the settings.
 */
internal fun permissionOf(permission: LocationPermission): YouAreHere.Permission = when (permission) {
    is LocationPermission.Granted -> YouAreHere.Permission.GRANTED
    is LocationPermission.NotGranted -> if (permission.canRequest == false) YouAreHere.Permission.DENIED else YouAreHere.Permission.UNKNOWN
    else -> YouAreHere.Permission.UNKNOWN
}
