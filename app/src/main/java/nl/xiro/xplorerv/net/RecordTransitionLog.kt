package nl.xiro.xplorerv.net

object RecordTransitionLog {
    fun line(
        step: String,
        detail: String,
        rssiDbm: Int?,
        heartbeatLatencyMs: Long?,
        hitBoxEnabled: Boolean,
        hitBoxPaused: Boolean,
    ): String {
        val cleanStep = step.removePrefix("RECORD_TRANSITION").trim().ifBlank { "step" }
        return "RECORD_TRANSITION $cleanStep $detail rssiDbm=${rssiDbm ?: "—"} " +
            "heartbeatLatencyMs=${heartbeatLatencyMs ?: "—"} " +
            "hitBoxEnabled=$hitBoxEnabled hitBoxPaused=$hitBoxPaused"
    }
}
