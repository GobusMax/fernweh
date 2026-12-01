package net.fernweh.ui

import net.fernweh.ui.record.clockText
import net.fernweh.ui.record.hoursAndMinutes
import kotlin.test.Test
import kotlin.test.assertEquals

class RecordingFormatTest {
    @Test
    fun clockShowsHoursMinutesSeconds() {
        assertEquals("1:24:05", clockText(5_045_000))
        assertEquals("0:00:00", clockText(0))
        assertEquals("0:00:59", clockText(59_999), "seconds count down, not up")
        assertEquals("12:00:00", clockText(43_200_000))
    }

    @Test
    fun spokenTimeIsHoursAndMinutes() {
        assertEquals(1 to 24, hoursAndMinutes(5_045_000))
        assertEquals(0 to 0, hoursAndMinutes(59_999))
    }
}
