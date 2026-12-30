package nl.xiro.xplorerv.vision

import nl.xiro.xplorerv.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HitBoxSettingsTest {
    @Test
    fun sanitizeFallsBackToSafeDefaults() {
        val dirty = AppSettings.defaults().copy(
            hitBoxColor = "pink",
            hitBoxBoxStyle = "blob",
            hitBoxStroke = "huge",
            hitBoxLabelMode = "emoji",
            hitBoxConfidencePct = 12,
            hitBoxCategory = "plants",
            hitBoxMaxBoxes = 99,
            hitBoxFps = "turbo",
        )
        val clean = HitBoxSettings.sanitize(dirty)
        assertEquals("green", clean.hitBoxColor)
        assertEquals("full", clean.hitBoxBoxStyle)
        assertEquals("normal", clean.hitBoxStroke)
        assertEquals("name_pct", clean.hitBoxLabelMode)
        assertEquals(50, clean.hitBoxConfidencePct)
        assertEquals("all", clean.hitBoxCategory)
        assertEquals(5, clean.hitBoxMaxBoxes)
        assertEquals("normal", clean.hitBoxFps)
    }

    @Test
    fun applyFiltersConfidenceCategoryAndMaxBoxes() {
        val boxes = listOf(
            box("person", 0.91f, 0.10f),
            box("car", 0.80f, 0.30f),
            box("dog", 0.70f, 0.50f),
            box("person", 0.40f, 0.70f),
            box("bicycle", 0.66f, 0.20f),
            box("cat", 0.55f, 0.40f),
        )
        val people = HitBoxSettings.apply(
            boxes,
            AppSettings.defaults().copy(hitBoxConfidencePct = 50, hitBoxCategory = "people", hitBoxMaxBoxes = 3),
        )
        assertEquals(listOf("person"), people.map { it.englishLabel }.distinct())
        assertEquals(1, people.size)
        assertEquals(0.91f, people.first().score, 0.0001f)

        val vehicles = HitBoxSettings.apply(
            boxes,
            AppSettings.defaults().copy(hitBoxConfidencePct = 65, hitBoxCategory = "vehicles", hitBoxMaxBoxes = 3),
        )
        assertEquals(listOf("car", "bicycle"), vehicles.map { it.englishLabel })

        val capped = HitBoxSettings.apply(
            boxes,
            AppSettings.defaults().copy(hitBoxConfidencePct = 35, hitBoxCategory = "all", hitBoxMaxBoxes = 3),
        )
        assertEquals(3, capped.size)
        assertEquals(listOf(0.91f, 0.80f, 0.70f), capped.map { it.score })
    }

    @Test
    fun fpsIntervalsMatchEcoNormalSmooth() {
        assertEquals(500L, HitBoxSettings.intervalMs("eco"))
        assertEquals(200L, HitBoxSettings.intervalMs("normal"))
        assertEquals(100L, HitBoxSettings.intervalMs("smooth"))
        assertEquals(0.50f, HitBoxSettings.scoreThreshold(50), 0.0001f)
        assertEquals(0.35f, HitBoxSettings.scoreThreshold(35), 0.0001f)
    }

    @Test
    fun summaryShowsOffOrConcreteOnValues() {
        assertEquals("Uit", HitBoxSettings.summary(AppSettings.defaults(), dutch = true))
        val on = AppSettings.defaults().copy(
            detectionEnabled = true,
            hitBoxColor = "yellow",
            hitBoxConfidencePct = 65,
            hitBoxCategory = "people",
        )
        assertEquals("Aan · Geel · 65% · Personen", HitBoxSettings.summary(on, dutch = true))
        assertEquals("On · Yellow · 65% · People", HitBoxSettings.summary(on, dutch = false))
    }

    @Test
    fun tapHitAndTrackFollowNearestMatchingLabel() {
        val person = box("person", 0.90f, 0.20f, top = 0.20f, size = 0.20f)
        val car = box("car", 0.88f, 0.70f, top = 0.60f, size = 0.18f)
        val boxes = listOf(person, car)
        assertEquals(person, HitBoxSettings.hitBoxAt(boxes, 0.28f, 0.28f))
        assertEquals(car, HitBoxSettings.hitBoxAt(boxes, 0.78f, 0.68f))
        assertNull(HitBoxSettings.hitBoxAt(boxes, 0.50f, 0.05f))

        val markedPerson = person.copy(trackId = 7)
        val movedPerson = box("person", 0.86f, 0.24f, top = 0.22f, size = 0.20f).copy(trackId = 7)
        val movedCar = box("car", 0.84f, 0.68f, top = 0.58f, size = 0.18f).copy(trackId = 8)
        val otherPerson = box("person", 0.85f, 0.40f, top = 0.22f, size = 0.20f).copy(trackId = 9)
        assertEquals(movedPerson, HitBoxSettings.trackHighlight(markedPerson, listOf(movedPerson, movedCar)))
        assertNull(HitBoxSettings.trackHighlight(markedPerson, listOf(otherPerson, movedCar)))
        val held = HitBoxSettings.followLockedHighlight(markedPerson, emptyList(), lastSeenMs = 1_000L, nowMs = 1_400L)
        assertEquals(markedPerson, held.first)
        val expired = HitBoxSettings.followLockedHighlight(markedPerson, listOf(otherPerson), lastSeenMs = 1_000L, nowMs = 1_700L)
        assertNull(expired.first)
        assertTrue(HitBoxSettings.isHighlighted(movedPerson, movedPerson))
        assertFalse(HitBoxSettings.isHighlighted(movedCar, movedPerson))
    }

    @Test
    fun personAlertSpeaksOnRisingEdgeThenCoolsDown() {
        val gate = PersonAlertGate(cooldownMs = 20_000L)
        assertFalse(gate.onFrame(1_000L, personPresent = true, enabled = false))
        gate.reset()
        assertTrue(gate.onFrame(2_000L, personPresent = true, enabled = true))
        assertFalse(gate.onFrame(3_000L, personPresent = true, enabled = true))
        assertFalse(gate.onFrame(4_000L, personPresent = false, enabled = true))
        assertFalse(gate.onFrame(10_000L, personPresent = true, enabled = true))
        assertFalse(gate.onFrame(11_000L, personPresent = false, enabled = true))
        assertTrue(gate.onFrame(23_000L, personPresent = true, enabled = true))
    }

    private fun box(
        english: String,
        score: Float,
        left: Float,
        top: Float = 0.10f,
        size: Float = 0.15f,
    ) = DetectionBox(
        left = left,
        top = top,
        right = left + size,
        bottom = top + size,
        labelNl = english,
        score = score,
        englishLabel = english,
    )
}
