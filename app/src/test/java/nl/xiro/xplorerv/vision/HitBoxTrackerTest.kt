package nl.xiro.xplorerv.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HitBoxTrackerTest {
    @Test
    fun nmsCollapsesSameLabelDuplicatesAndKeepsHighestScore() {
        val strong = box("person", 0.92f, 0.10f, 0.10f, 0.40f, 0.50f)
        val weak = box("person", 0.61f, 0.12f, 0.12f, 0.41f, 0.51f)
        val car = box("car", 0.80f, 0.60f, 0.60f, 0.90f, 0.90f)
        val kept = HitBoxNms.suppress(listOf(weak, strong, car))
        assertEquals(2, kept.size)
        assertEquals(0.92f, kept.first { it.englishLabel == "person" }.score, 0.0001f)
        assertTrue(kept.any { it.englishLabel == "car" })
    }

    @Test
    fun trackerMatchesByIouAndSmoothsWithEma() {
        val tracker = HitBoxTracker()
        val first = box("person", 0.90f, 0.10f, 0.10f, 0.40f, 0.50f)
        tracker.update(listOf(first), 1_000L)
        val moved = box("person", 0.88f, 0.14f, 0.14f, 0.44f, 0.54f)
        val smoothed = tracker.update(listOf(moved), 1_200L).single()
        val alpha = HitBoxTracker.EMA_ALPHA
        val keep = 1f - alpha
        assertEquals(alpha * 0.14f + keep * 0.10f, smoothed.left, 0.0001f)
        assertEquals(alpha * 0.14f + keep * 0.10f, smoothed.top, 0.0001f)
        assertFalse(smoothed.held)
        assertEquals(1f, smoothed.alpha, 0.0001f)
    }

    @Test
    fun missedFramesHoldUntilGraceThenExpire() {
        val tracker = HitBoxTracker()
        val person = box("person", 0.91f, 0.10f, 0.10f, 0.30f, 0.40f)
        val first = tracker.update(listOf(person), 1_000L).single()
        val held = tracker.update(emptyList(), 1_200L)
        assertEquals(1, held.size)
        assertTrue(held.single().held)
        assertEquals(first.trackId, held.single().trackId)
        assertEquals(HitBoxTracker.HOLD_ALPHA, held.single().alpha, 0.0001f)
        val stillHeld = tracker.update(emptyList(), 1_000L + HitBoxTracker.GRACE_MS)
        assertEquals(1, stillHeld.size)
        val expired = tracker.update(emptyList(), 1_000L + HitBoxTracker.GRACE_MS + 1)
        assertTrue(expired.isEmpty())
    }

    @Test
    fun graceWindowDropsHoldAfterTimeout() {
        val tracker = HitBoxTracker()
        tracker.update(listOf(box("dog", 0.80f, 0.2f, 0.2f, 0.4f, 0.4f)), 1_000L)
        val expired = tracker.update(emptyList(), 1_000L + HitBoxTracker.GRACE_MS + 1)
        assertTrue(expired.isEmpty())
    }

    @Test
    fun resetClearsTracksOnOffOrDisconnect() {
        val tracker = HitBoxTracker()
        tracker.update(listOf(box("car", 0.77f, 0.1f, 0.1f, 0.3f, 0.3f)), 500L)
        tracker.reset()
        val after = tracker.update(emptyList(), 600L)
        assertTrue(after.isEmpty())
    }

    private fun box(
        label: String,
        score: Float,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) = DetectionBox(left, top, right, bottom, label, score, label)
}
