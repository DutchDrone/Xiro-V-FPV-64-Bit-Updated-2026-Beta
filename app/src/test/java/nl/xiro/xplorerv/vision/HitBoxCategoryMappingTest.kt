package nl.xiro.xplorerv.vision

import nl.xiro.xplorerv.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HitBoxCategoryMappingTest {
    @Test
    fun dutchFiltersMapToEnglishCocoLabels() {
        assertTrue(HitBoxSettings.matchesCategory("person", HitBoxSettings.CATEGORY_PEOPLE))
        assertTrue(HitBoxSettings.matchesCategory("PERSON", HitBoxSettings.CATEGORY_PEOPLE))
        assertTrue(HitBoxSettings.matchesCategory("persoon", HitBoxSettings.CATEGORY_PEOPLE))
        assertFalse(HitBoxSettings.matchesCategory("car", HitBoxSettings.CATEGORY_PEOPLE))

        assertTrue(HitBoxSettings.matchesCategory("car", HitBoxSettings.CATEGORY_VEHICLES))
        assertTrue(HitBoxSettings.matchesCategory("motorcycle", HitBoxSettings.CATEGORY_VEHICLES))
        assertTrue(HitBoxSettings.matchesCategory("auto", HitBoxSettings.CATEGORY_VEHICLES))
        assertTrue(HitBoxSettings.matchesCategory("motor", HitBoxSettings.CATEGORY_VEHICLES))

        assertTrue(HitBoxSettings.matchesCategory("dog", HitBoxSettings.CATEGORY_ANIMALS))
        assertTrue(HitBoxSettings.matchesCategory("bird", HitBoxSettings.CATEGORY_ANIMALS))
        assertTrue(HitBoxSettings.matchesCategory("hond", HitBoxSettings.CATEGORY_ANIMALS))
        assertTrue(HitBoxSettings.matchesCategory("vogel", HitBoxSettings.CATEGORY_ANIMALS))
    }

    @Test
    fun applyUsesCanonicalEnglishEvenWhenOnlyDutchLabelIsPresent() {
        val boxes = listOf(
            DetectionBox(0.1f, 0.1f, 0.3f, 0.4f, "persoon", 0.9f, englishLabel = ""),
            DetectionBox(0.4f, 0.4f, 0.7f, 0.8f, "auto", 0.8f, englishLabel = ""),
        )
        val people = HitBoxSettings.apply(
            boxes,
            AppSettings.defaults().copy(hitBoxCategory = "people", hitBoxConfidencePct = 50, hitBoxMaxBoxes = 5),
        )
        assertEquals(1, people.size)
        assertEquals("persoon", people.single().labelNl)
    }
}
