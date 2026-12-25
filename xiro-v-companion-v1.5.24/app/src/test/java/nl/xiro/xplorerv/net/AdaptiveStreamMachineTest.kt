package nl.xiro.xplorerv.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveStreamMachineTest {
    @Test
    fun sustainedDegradationLowersBitrateBeforeResolution() {
        var state = AdaptiveStreamState(rung = AdaptiveRung.SHARP)
        val bad = sample(nowMs = 0L, stalled = true)
        var action: AdaptiveAction? = null
        for (t in 0L..7_000L step 1_000L) {
            val result = AdaptiveStreamMachine.tick(state, bad.copy(nowMs = t))
            state = result.first
            if (result.second != null) action = result.second
        }
        assertTrue(action is AdaptiveAction.SetBitrate)
        assertEquals(StreamQuickPresets.BALANCED_KBPS, (action as AdaptiveAction.SetBitrate).kbps)
        assertEquals(AdaptiveRung.SHARP_LOW, state.rung)
        assertEquals(listOf(2014), state.invokedCommands)
        assertFalse(state.invokedCommands.any { it in AdaptiveStreamMachine.FORBIDDEN_CMDS })
    }

    @Test
    fun hysteresisPreventsOscillationDuringCooldown() {
        var state = AdaptiveStreamState(rung = AdaptiveRung.BALANCED, lastChangeAtMs = 0L)
        val bad = sample(nowMs = 0L, stalled = true)
        for (t in 0L..7_000L step 1_000L) {
            state = AdaptiveStreamMachine.tick(state, bad.copy(nowMs = t)).first
        }
        val afterDrop = state.rung
        assertEquals(AdaptiveRung.BALANCED_LOW, afterDrop)
        val healthy = sample(nowMs = 8_000L, stalled = false)
        val duringCooldown = AdaptiveStreamMachine.tick(state, healthy)
        assertNull(duringCooldown.second)
        assertEquals(afterDrop, duringCooldown.first.rung)
        val flipBack = AdaptiveStreamMachine.tick(duringCooldown.first, bad.copy(nowMs = 9_000L))
        assertNull(flipBack.second)
        assertEquals(afterDrop, flipBack.first.rung)
    }

    @Test
    fun sustainedRecoveryStepsUp() {
        var state = AdaptiveStreamState(rung = AdaptiveRung.RANGE, lastChangeAtMs = 0L)
        val good = sample(nowMs = 0L, stalled = false)
        var action: AdaptiveAction? = null
        for (t in 0L..18_000L step 1_000L) {
            val result = AdaptiveStreamMachine.tick(state, good.copy(nowMs = t))
            state = result.first
            if (result.second != null) action = result.second
        }
        assertTrue(action is AdaptiveAction.SetBitrate || action is AdaptiveAction.SetResolution)
        assertEquals(AdaptiveRung.BALANCED_LOW, state.rung)
        assertFalse(state.invokedCommands.any { it == 2002 || it == 2013 })
    }

    @Test
    fun rejectedCommandStopsRetriesUntilReconnect() {
        var state = AdaptiveStreamState(rung = AdaptiveRung.SHARP)
        state = AdaptiveStreamMachine.onRejected(state, 2014)
        val bad = sample(nowMs = 0L, stalled = true)
        var action: AdaptiveAction? = null
        for (t in 0L..20_000L step 1_000L) {
            val result = AdaptiveStreamMachine.tick(state, bad.copy(nowMs = t))
            state = result.first
            if (result.second != null) action = result.second
        }
        assertNull(action)
        assertTrue(state.blockedBitrate)
        state = AdaptiveStreamMachine.onReconnected(state)
        assertFalse(state.blockedBitrate)
        for (t in 21_000L..28_000L step 1_000L) {
            val result = AdaptiveStreamMachine.tick(state, bad.copy(nowMs = t))
            state = result.first
            if (result.second != null) action = result.second
        }
        assertTrue(action is AdaptiveAction.SetBitrate)
    }

    @Test
    fun neverInvokesRecordingCommands() {
        var state = AdaptiveStreamState(rung = AdaptiveRung.SHARP)
        val bad = sample(nowMs = 0L, heartbeatTimeout = true, rssiDbm = -90)
        repeat(40) { i ->
            state = AdaptiveStreamMachine.tick(state, bad.copy(nowMs = i * 1_000L)).first
        }
        assertTrue(state.invokedCommands.isNotEmpty())
        assertTrue(state.invokedCommands.all { it == 2010 || it == 2014 })
        assertFalse(state.invokedCommands.contains(2002))
        assertFalse(state.invokedCommands.contains(2013))
    }

    private fun sample(
        nowMs: Long,
        stalled: Boolean = false,
        heartbeatTimeout: Boolean = false,
        rssiDbm: Int? = -55,
    ) = AdaptiveLinkSample(
        nowMs = nowMs,
        connected = true,
        stalled = stalled,
        reconnectsInWindow = if (stalled) 1 else 0,
        dropRatePerSec = if (stalled) 8f else 0.2f,
        observedBitrateBps = if (stalled) 200_000 else 1_200_000,
        expectedBitrateBps = 1_200_000,
        heartbeatTimeout = heartbeatTimeout,
        heartbeatLatencyMs = if (heartbeatTimeout) 2_000L else 40L,
        rssiDbm = rssiDbm,
    )
}
