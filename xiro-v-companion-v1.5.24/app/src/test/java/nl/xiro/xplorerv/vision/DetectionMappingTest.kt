package nl.xiro.xplorerv.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectionMappingTest {
    @Test
    fun dutchLabelsCoverCommonCocoClasses() {
        assertEquals("persoon", DutchCocoLabels.dutch("person"))
        assertEquals("auto", DutchCocoLabels.dutch("car"))
        assertEquals("motor", DutchCocoLabels.dutch("motorcycle"))
        assertEquals("fiets", DutchCocoLabels.dutch("bicycle"))
        assertEquals("hond", DutchCocoLabels.dutch("dog"))
        assertEquals("kat", DutchCocoLabels.dutch("cat"))
        assertEquals("vogel", DutchCocoLabels.dutch("bird"))
        assertEquals("boot", DutchCocoLabels.dutch("boat"))
        assertEquals("vrachtwagen", DutchCocoLabels.dutch("truck"))
        assertEquals("bus", DutchCocoLabels.dutch("bus"))
        assertEquals("persoon 87%", DutchCocoLabels.overlayLabel("person", 0.87f))
    }

    @Test
    fun overlayMapsNormalizedBoxToViewPixels() {
        val box = DetectionOverlayMath.normalize(32f, 18f, 160f, 90f, 320, 180, "car", 0.91f)
        assertNotNull(box)
        assertEquals("auto", box!!.labelNl)
        val mapped = DetectionOverlayMath.mapToView(box, 1280f, 720f)
        assertEquals(128f, mapped.left, 0.1f)
        assertEquals(72f, mapped.top, 0.1f)
        assertEquals(640f, mapped.right, 0.1f)
        assertEquals(360f, mapped.bottom, 0.1f)
        assertTrue(mapped.label.startsWith("auto "))
        assertTrue(mapped.label.contains("91%"))
    }
}
