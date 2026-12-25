package nl.xiro.xplorerv.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HitBoxPacingTest {
    @Test
    fun staysOnUserIntervalWhenInferenceFitsBudget() {
        val delay = HitBoxPacing.nextDelayMs(intervalMs = 200L, inferenceMs = 40L)
        assertEquals(160L, delay)
    }

    @Test
    fun stretchesDelayWhenInferenceExceedsEightyPercentBudget() {
        val delay = HitBoxPacing.nextDelayMs(intervalMs = 200L, inferenceMs = 180L)
        assertTrue("high inference must stretch beyond leftover 20 ms", delay > 20L)
        val stretchedCycle = delay + 180L
        assertTrue(stretchedCycle >= (180L / 0.80f).toLong())
    }
}
