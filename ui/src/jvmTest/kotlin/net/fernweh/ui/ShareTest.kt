package net.fernweh.ui

import net.fernweh.data.Origin
import kotlin.test.Test
import kotlin.test.assertEquals

class ShareTest {
    @Test
    fun recordingsHideTheirEndsByDefault() {
        assertEquals(true, hidesEndsByDefault(Origin.RECORDING), "a recording starts and ends at the user's door")
        assertEquals(false, hidesEndsByDefault(Origin.IMPORT), "an imported trail is someone else's route")
        assertEquals(false, hidesEndsByDefault(Origin.PLAN))
    }
}
