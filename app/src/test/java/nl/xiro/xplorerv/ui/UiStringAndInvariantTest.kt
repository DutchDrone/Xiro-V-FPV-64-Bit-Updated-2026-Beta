package nl.xiro.xplorerv.ui

import nl.xiro.xplorerv.data.AppMode
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.vision.HitBoxModel
import nl.xiro.xplorerv.vision.HitBoxSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UiStringAndInvariantTest {
    @Test
    fun dutchAndEnglishStringCatalogsHaveTheSameKeysAndNoBlankValues() {
        val en = stringEntries(resolve("src/main/res/values/strings.xml", "app/src/main/res/values/strings.xml"))
        val nl = stringEntries(resolve("src/main/res/values-nl/strings.xml", "app/src/main/res/values-nl/strings.xml"))
        assertEquals(en.keys, nl.keys)
        assertTrue(en.size >= 600)
        en.forEach { (key, value) ->
            assertTrue("empty EN $key", value.isNotBlank())
            assertTrue("empty NL $key", nl.getValue(key).isNotBlank())
        }
        assertTrue(en.getValue("export_copy_all").contains("Copy all"))
        assertTrue(nl.getValue("export_copy_all").contains("Kopieer alles"))
        assertTrue(en.getValue("export_share_all").contains("Share all"))
        assertTrue(nl.getValue("export_share_all").contains("Deel alles"))
        assertTrue(en.getValue("settings_rtsp_transport_note").contains("Auto is the default"))
        assertTrue(nl.getValue("settings_rtsp_transport_note").contains("Auto is de standaard"))
    }

    @Test
    fun simpleModeHidesAdvancedWifiBadgeAndKeepsPrivacyDefaults() {
        val defaults = AppSettings.defaults()
        assertEquals(AppMode.SIMPLE, defaults.appMode)
        assertTrue(defaults.gpsMasked)
        assertTrue(defaults.gpsRedacted)
        assertTrue(defaults.showWifiHudBadge)
        val simpleHudBadge = defaults.showWifiHudBadge && !defaults.appMode.simple
        assertFalse(simpleHudBadge)
        val advanced = defaults.copy(appMode = AppMode.ADVANCED)
        assertTrue(advanced.showWifiHudBadge && !advanced.appMode.simple)
    }

    @Test
    fun hitBoxLite0Lite2ColorsAndTapHighlightStaySanitized() {
        assertEquals(HitBoxModel.LITE0, HitBoxModel.fromStorage(null))
        assertEquals(HitBoxModel.LITE2, HitBoxModel.fromStorage("lite2"))
        HitBoxSettings.COLORS.forEach { color ->
            val kept = HitBoxSettings.sanitize(AppSettings.defaults().copy(hitBoxColor = color))
            assertEquals(color, kept.hitBoxColor)
            assertTrue(HitBoxSettings.colorArgb(color) != 0L)
        }
        val defaults = AppSettings.defaults()
        assertTrue(defaults.hitBoxTapHighlight)
        assertEquals("green", defaults.hitBoxColor)
        assertEquals("lite0", defaults.hitBoxModel)
        val sanitized = nl.xiro.xplorerv.data.SettingsValidator.sanitize(
            defaults.copy(hitBoxColor = "purple", hitBoxModel = "lite9", hitBoxTapHighlight = true),
        )
        assertEquals("green", sanitized.hitBoxColor)
        assertEquals("lite0", sanitized.hitBoxModel)
        assertTrue(sanitized.hitBoxTapHighlight)
        val lite2 = HitBoxSettings.sanitize(defaults.copy(hitBoxModel = "lite2", hitBoxTapHighlight = false))
        assertEquals("lite2", lite2.hitBoxModel)
        assertFalse(lite2.hitBoxTapHighlight)
    }

    private fun resolve(vararg paths: String): File = paths.map(::File).first { it.exists() }

    private fun stringEntries(file: File): Map<String, String> {
        val regex = Regex("""<string name="([^"]+)">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        return regex.findAll(file.readText()).associate { it.groupValues[1] to it.groupValues[2] }
    }
}
