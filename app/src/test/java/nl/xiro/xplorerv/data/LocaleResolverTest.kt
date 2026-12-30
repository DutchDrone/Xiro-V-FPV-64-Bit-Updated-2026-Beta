package nl.xiro.xplorerv.data

import nl.xiro.xplorerv.vision.DutchCocoLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class LocaleResolverTest {
    @Test
    fun systemFollowsDutchDeviceAndOtherwiseEnglish() {
        assertEquals("nl", LocaleResolver.resolve(AppLanguage.SYSTEM, Locale.forLanguageTag("nl-NL")).language)
        assertEquals("en", LocaleResolver.resolve(AppLanguage.SYSTEM, Locale.US).language)
        assertEquals("nl", LocaleResolver.resolve(AppLanguage.DUTCH, Locale.US).language)
        assertEquals("en", LocaleResolver.resolve(AppLanguage.ENGLISH, Locale.forLanguageTag("nl")).language)
        assertTrue(LocaleResolver.isDutch(AppLanguage.SYSTEM, Locale.forLanguageTag("nl")))
        assertFalse(LocaleResolver.isDutch(AppLanguage.SYSTEM, Locale.GERMANY))
    }

    @Test
    fun detectorLabelsExistInDutchAndEnglish() {
        assertEquals("persoon", DutchCocoLabels.label("person", dutch = true))
        assertEquals("person", DutchCocoLabels.label("person", dutch = false))
        assertEquals("auto", DutchCocoLabels.label("car", dutch = true))
        assertEquals("car", DutchCocoLabels.label("car", dutch = false))
        assertEquals("person 87%", DutchCocoLabels.overlayLabel("person", 0.87f, dutch = false))
        assertEquals("persoon 87%", DutchCocoLabels.overlayLabel("person", 0.87f, dutch = true))
    }
}
