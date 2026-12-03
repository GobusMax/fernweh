package net.fernweh.ui

import net.fernweh.ui.settings.LanguageChoice
import kotlin.test.Test
import kotlin.test.assertEquals

class LanguageTest {
    @Test
    fun choiceFollowsTheTag() {
        assertEquals(LanguageChoice.PHONE, LanguageChoice.of(null), "nothing chosen: the phone's language")
        assertEquals(LanguageChoice.GERMAN, LanguageChoice.of("de"))
        assertEquals(LanguageChoice.GERMAN, LanguageChoice.of("de-CH"))
        assertEquals(LanguageChoice.ENGLISH, LanguageChoice.of("en-GB"))
        assertEquals(LanguageChoice.ENGLISH, LanguageChoice.of("fr"), "the app speaks English and German only")
        assertEquals(listOf(null, "en", "de"), LanguageChoice.entries.map { it.tag })
    }
}
