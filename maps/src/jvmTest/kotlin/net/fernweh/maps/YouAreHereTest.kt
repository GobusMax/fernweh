package net.fernweh.maps

import org.maplibre.compose.location.LocationAccuracyAuthorization
import org.maplibre.compose.location.LocationPermission
import kotlin.test.Test
import kotlin.test.assertEquals

class YouAreHereTest {
    @Test
    fun notGrantedBeforeAskingMeansAskNotRefused() {
        // Android reports "not granted" before the app ever asked; only canRequest = false is a refusal for good.
        fun notGranted(canRequest: Boolean?) = permissionOf(LocationPermission.NotGranted(canRequest, shouldShowRationale = false))
        assertEquals(YouAreHere.Permission.UNKNOWN, notGranted(canRequest = null))
        assertEquals(YouAreHere.Permission.UNKNOWN, notGranted(canRequest = true))
        assertEquals(YouAreHere.Permission.DENIED, notGranted(canRequest = false))
        assertEquals(YouAreHere.Permission.UNKNOWN, permissionOf(LocationPermission.NotDetermined))
    }

    @Test
    fun onlyAPreciseGrantCanRecord() {
        kotlin.test.assertTrue(preciseOf(LocationPermission.Granted(LocationAccuracyAuthorization.Precise)))
        kotlin.test.assertFalse(preciseOf(LocationPermission.Granted(LocationAccuracyAuthorization.Approximate)))
        kotlin.test.assertFalse(preciseOf(LocationPermission.NotGranted(canRequest = true, shouldShowRationale = false)))
    }
}
