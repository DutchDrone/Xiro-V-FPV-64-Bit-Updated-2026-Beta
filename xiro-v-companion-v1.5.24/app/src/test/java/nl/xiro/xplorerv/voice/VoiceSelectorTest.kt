package nl.xiro.xplorerv.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class VoiceSelectorTest {
    @Test
    fun prefersFemaleLocaleVoiceAndFallsBackWhenEmpty() {
        assertNull(VoiceSelector.pick(emptyList(), Locale.forLanguageTag("nl-NL")))
        val male = VoiceCandidate("nl-nl-x-mad-local", Locale.forLanguageTag("nl-NL"), features = setOf("male"))
        val female = VoiceCandidate("nl-nl-x-lfc-local", Locale.forLanguageTag("nl-NL"), features = setOf("female"))
        val english = VoiceCandidate("en-us-x-sfg-local", Locale.US, features = setOf("female"))
        val picked = VoiceSelector.pick(listOf(male, female, english), Locale.forLanguageTag("nl-NL"))
        assertEquals(female.name, picked?.name)
        assertTrue(VoiceSelector.score(female, Locale.forLanguageTag("nl-NL")) > VoiceSelector.score(male, Locale.forLanguageTag("nl-NL")))
        val fallback = VoiceSelector.pick(listOf(english), Locale.forLanguageTag("nl-NL"))
        assertEquals(english.name, fallback?.name)
    }
}
