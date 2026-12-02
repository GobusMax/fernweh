package net.fernweh.plugins.ridgelight

import kotlin.test.Test
import kotlin.test.assertEquals

class WordsTest {
    @Test
    fun aDurationWrapsAsOneValue() {
        assertEquals("2 h 10 min", Words.duration(7_800.0))
        assertEquals("45 min", Words.duration(2_700.0))
    }
}
