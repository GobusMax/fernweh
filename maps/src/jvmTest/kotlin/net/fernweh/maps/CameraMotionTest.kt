package net.fernweh.maps

import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.spatialk.geojson.Position
import kotlin.test.Test
import kotlin.test.assertEquals

class CameraMotionTest {
    private fun scale(factor: Float) = object : MotionDurationScale {
        override val scaleFactor = factor
    }

    @Test
    fun cameraJumpsWhenAnimationsAreOff() = runBlocking {
        assertEquals(false, reduceMotion(), "no motion scale: animate as usual")
        assertEquals(true, withContext(scale(0f)) { reduceMotion() }, "\"Remove animations\" sets the scale to 0")
        assertEquals(false, withContext(scale(1f)) { reduceMotion() })
    }

    @Test
    fun aJumpKeepsWhatTheMoveLeavesOut() {
        val now = CameraPosition(center = Position(7.0, 46.0), zoom = 10.0, bearing = 30.0, pitch = 5.0)
        assertEquals(now.copy(zoom = 11.0), jumpTarget(now, CameraUpdate(zoom = 11.0)))
        val turned = jumpTarget(now, CameraUpdate(center = Position(8.0, 47.0), bearing = 0.0))
        assertEquals(now.copy(center = Position(8.0, 47.0), bearing = 0.0), turned)
    }
}
