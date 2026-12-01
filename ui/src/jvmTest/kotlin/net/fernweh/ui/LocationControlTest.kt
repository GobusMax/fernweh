package net.fernweh.ui

import net.fernweh.maps.YouAreHere.Permission
import net.fernweh.ui.map.Follow
import net.fernweh.ui.map.LocationControl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocationControlTest {
    @Test
    fun refusingTheSystemDialogEndsFollow() {
        val control = LocationControl()
        control.tap(Permission.UNKNOWN) {}
        assertTrue(control.asking)
        control.agreed()
        assertEquals(Follow.NORTH_UP, control.follow)
        control.answered(Permission.UNKNOWN) // still not granted after the dialog: "Don't allow", or dismissed
        assertEquals(Follow.OFF, control.follow)
        assertFalse(control.locating)
    }

    @Test
    fun allowingKeepsFollowing() {
        val control = LocationControl()
        control.agreed()
        control.answered(Permission.GRANTED)
        assertEquals(Follow.NORTH_UP, control.follow)
        assertTrue(control.locating)
    }

    @Test
    fun cyclingToOffStopsTracking() {
        val control = LocationControl()
        repeat(3) { control.tap(Permission.GRANTED) {} }
        assertEquals(Follow.OFF, control.follow)
        assertFalse(control.locating, "off by the button: no GPS running in the background")
    }

    @Test
    fun panningEndsFollowButKeepsTheDot() {
        val control = LocationControl()
        control.tap(Permission.GRANTED) {}
        control.panned()
        assertEquals(Follow.OFF, control.follow)
        assertTrue(control.locating)
    }

    @Test
    fun withoutTurningFollowSkipsHeading() {
        val control = LocationControl()
        control.headingAllowed = false
        control.tap(Permission.GRANTED) {}
        assertEquals(Follow.NORTH_UP, control.follow)
        control.tap(Permission.GRANTED) {}
        assertEquals(Follow.OFF, control.follow, "north up goes straight back to off: the map never turns")
    }

    @Test
    fun turningSwitchedOffLeavesHeadingMode() {
        val control = LocationControl()
        repeat(2) { control.tap(Permission.GRANTED) {} }
        assertEquals(Follow.HEADING, control.follow)
        control.headingAllowed = false
        assertEquals(Follow.NORTH_UP, control.follow)
    }

    @Test
    fun recordingStartsFollowing() {
        val control = LocationControl()
        control.followForRecording()
        assertEquals(Follow.NORTH_UP, control.follow)
        assertTrue(control.locating)
    }
}
