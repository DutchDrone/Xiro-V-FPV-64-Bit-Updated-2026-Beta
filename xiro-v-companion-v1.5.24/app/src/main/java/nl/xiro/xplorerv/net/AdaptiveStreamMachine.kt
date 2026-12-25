package nl.xiro.xplorerv.net

/**
 * Live-view only adaptive ladder. Never emits cmd=2002 or cmd=2013.
 * Bitrate (2014) steps before resolution (2010). Hysteresis prevents flapping.
 */
enum class AdaptiveRung(
    val id: String,
    val resolutionId: String,
    val liveSizePar: String,
    val bitrateKbps: String,
) {
    SHARP("sharp", "sharp", "0", StreamQuickPresets.SHARP_KBPS),
    SHARP_LOW("sharp-low", "sharp", "0", StreamQuickPresets.BALANCED_KBPS),
    BALANCED("balanced", "balanced", "2", StreamQuickPresets.BALANCED_KBPS),
    BALANCED_LOW("balanced-low", "balanced", "2", StreamQuickPresets.RANGE_KBPS),
    RANGE("range", "range", "3", StreamQuickPresets.RANGE_KBPS);

    fun lower(): AdaptiveRung? = entries.getOrNull(ordinal + 1)
    fun higher(): AdaptiveRung? = entries.getOrNull(ordinal - 1)
}

data class AdaptiveLinkSample(
    val nowMs: Long,
    val connected: Boolean,
    val stalled: Boolean = false,
    val reconnectsInWindow: Int = 0,
    val dropRatePerSec: Float = 0f,
    val observedBitrateBps: Int? = null,
    val expectedBitrateBps: Int? = null,
    val heartbeatTimeout: Boolean = false,
    val heartbeatLatencyMs: Long? = null,
    val rssiDbm: Int? = null,
    val recording: Boolean = false,
    val recordCooldown: Boolean = false,
)

data class AdaptiveStreamState(
    val rung: AdaptiveRung = AdaptiveRung.BALANCED,
    val degradedSinceMs: Long? = null,
    val healthySinceMs: Long? = null,
    val lastChangeAtMs: Long = 0L,
    val blockedBitrate: Boolean = false,
    val blockedResolution: Boolean = false,
    val lastAction: String? = null,
    val invokedCommands: List<Int> = emptyList(),
)

sealed class AdaptiveAction {
    data class SetBitrate(val kbps: String, val rung: AdaptiveRung) : AdaptiveAction()
    data class SetResolution(val par: String, val rung: AdaptiveRung) : AdaptiveAction()
}

object AdaptiveStreamMachine {
    const val DEGRADED_HOLD_MS = 7_000L
    const val STEP_COOLDOWN_MS = 10_000L
    const val HEALTHY_HOLD_MS = 18_000L
    const val CMD_LIVE_SIZE = 2010
    const val CMD_LIVE_BITRATE = 2014
    val FORBIDDEN_CMDS = setOf(2002, 2013)

    fun displayLabel(rung: AdaptiveRung, dutch: Boolean = false): String {
        val name = when (rung.resolutionId) {
            "range" -> if (dutch) "Bereik" else "Range"
            "sharp" -> if (dutch) "Scherp" else "Sharp"
            else -> if (dutch) "Gebalanceerd" else "Balanced"
        }
        return "Auto ($name)"
    }

    fun isDegraded(sample: AdaptiveLinkSample): Boolean {
        if (!sample.connected) return true
        if (sample.stalled) return true
        if (sample.reconnectsInWindow >= 1) return true
        if (sample.dropRatePerSec >= 5f) return true
        if (sample.heartbeatTimeout) return true
        if ((sample.heartbeatLatencyMs ?: 0L) >= 800L) return true
        if (sample.rssiDbm != null && sample.rssiDbm <= -82) return true
        val observed = sample.observedBitrateBps
        val expected = sample.expectedBitrateBps
        if (observed != null && expected != null && expected > 0 && observed < expected / 2) return true
        return false
    }

    fun isHealthy(sample: AdaptiveLinkSample): Boolean {
        if (!sample.connected || sample.stalled || sample.heartbeatTimeout) return false
        if (sample.reconnectsInWindow > 0) return false
        if (sample.dropRatePerSec >= 2f) return false
        if ((sample.heartbeatLatencyMs ?: 0L) >= 500L) return false
        if (sample.rssiDbm != null && sample.rssiDbm < -75) return false
        val observed = sample.observedBitrateBps
        val expected = sample.expectedBitrateBps
        if (observed != null && expected != null && expected > 0 && observed < (expected * 3) / 4) return false
        return true
    }

    fun tick(state: AdaptiveStreamState, sample: AdaptiveLinkSample): Pair<AdaptiveStreamState, AdaptiveAction?> {
        if (sample.recording || sample.recordCooldown) {
            return state.copy(lastAction = "paused-recording") to null
        }
        if (!sample.connected) {
            return state.copy(
                degradedSinceMs = null,
                healthySinceMs = null,
                lastAction = "paused-disconnected",
            ) to null
        }
        val now = sample.nowMs
        val degraded = isDegraded(sample)
        val healthy = isHealthy(sample)
        var next = state.copy(
            degradedSinceMs = if (degraded) state.degradedSinceMs ?: now else null,
            healthySinceMs = if (healthy) state.healthySinceMs ?: now else null,
        )
        val cooled = now - state.lastChangeAtMs >= STEP_COOLDOWN_MS || state.lastChangeAtMs == 0L
        if (degraded && next.degradedSinceMs != null && now - next.degradedSinceMs!! >= DEGRADED_HOLD_MS && cooled) {
            val target = state.rung.lower() ?: return next.copy(lastAction = "floor") to null
            val action = actionFor(state.rung, target, state) ?: return next.copy(lastAction = "blocked") to null
            return next.copy(
                rung = target,
                lastChangeAtMs = now,
                degradedSinceMs = now,
                healthySinceMs = null,
                lastAction = actionLabel(action),
                invokedCommands = next.invokedCommands + commandOf(action),
            ) to action
        }
        if (healthy && next.healthySinceMs != null && now - next.healthySinceMs!! >= HEALTHY_HOLD_MS && cooled) {
            val target = state.rung.higher() ?: return next.copy(lastAction = "ceiling") to null
            val action = actionFor(state.rung, target, state) ?: return next.copy(lastAction = "blocked") to null
            return next.copy(
                rung = target,
                lastChangeAtMs = now,
                healthySinceMs = now,
                degradedSinceMs = null,
                lastAction = actionLabel(action),
                invokedCommands = next.invokedCommands + commandOf(action),
            ) to action
        }
        return next to null
    }

    fun onRejected(state: AdaptiveStreamState, cmd: Int): AdaptiveStreamState {
        return when (cmd) {
            CMD_LIVE_BITRATE -> state.copy(blockedBitrate = true, lastAction = "reject-2014")
            CMD_LIVE_SIZE -> state.copy(blockedResolution = true, lastAction = "reject-2010")
            else -> state
        }
    }

    fun onReconnected(state: AdaptiveStreamState): AdaptiveStreamState {
        return state.copy(blockedBitrate = false, blockedResolution = false, lastAction = "reconnect-clear")
    }

    private fun actionFor(from: AdaptiveRung, to: AdaptiveRung, state: AdaptiveStreamState): AdaptiveAction? {
        if (from.bitrateKbps != to.bitrateKbps) {
            if (state.blockedBitrate) return null
            return AdaptiveAction.SetBitrate(to.bitrateKbps, to)
        }
        if (from.liveSizePar != to.liveSizePar) {
            if (state.blockedResolution) return null
            return AdaptiveAction.SetResolution(to.liveSizePar, to)
        }
        return null
    }

    private fun commandOf(action: AdaptiveAction): Int = when (action) {
        is AdaptiveAction.SetBitrate -> CMD_LIVE_BITRATE
        is AdaptiveAction.SetResolution -> CMD_LIVE_SIZE
    }

    private fun actionLabel(action: AdaptiveAction): String = when (action) {
        is AdaptiveAction.SetBitrate -> "2014=${action.kbps}"
        is AdaptiveAction.SetResolution -> "2010=${action.par}"
    }
}

object AdaptiveStreamStore {
    val snapshot = kotlinx.coroutines.flow.MutableStateFlow(AdaptiveStreamState())

    @Volatile
    var debugLine: String = "Auto idle"

    fun publish(state: AdaptiveStreamState, debug: String = state.lastAction ?: "Auto idle") {
        snapshot.value = state
        debugLine = debug
    }
}
