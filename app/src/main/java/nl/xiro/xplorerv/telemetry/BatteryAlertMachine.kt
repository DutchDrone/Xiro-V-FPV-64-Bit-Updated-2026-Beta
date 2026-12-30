package nl.xiro.xplorerv.telemetry

data class BatteryAlertEvent(
    val threshold: Int,
    val label: String,
    val pct: Int,
)

/**
 * One-shot per drempel per vluchtsessie.
 * Vuurt alleen bij een echte daling door 30% of 20% op verse b[52]-telemetrie.
 * Reset als de kandidaat weer meer dan 5% boven de drempel komt, of bij resetSession().
 */
class BatteryAlertMachine(
    private val lowThreshold: Int = BatteryThresholds.WARN,
    private val criticalThreshold: Int = BatteryThresholds.CRITICAL,
    private val hysteresisPct: Int = BatteryThresholds.HYSTERESIS_PCT,
) {
    private var lastPct: Int? = null
    private var firedLow = false
    private var firedCritical = false

    fun resetSession() {
        lastPct = null
        firedLow = false
        firedCritical = false
    }

    fun onSample(pct: Int?, stale: Boolean, listening: Boolean): List<BatteryAlertEvent> {
        if (!listening || stale || pct == null || pct !in 0..100) {
            return emptyList()
        }
        val previous = lastPct
        lastPct = pct
        if (pct > lowThreshold + hysteresisPct) firedLow = false
        if (pct > criticalThreshold + hysteresisPct) firedCritical = false
        if (previous == null) return emptyList()

        val events = mutableListOf<BatteryAlertEvent>()
        if (!firedLow && previous > lowThreshold && pct <= lowThreshold) {
            firedLow = true
            val lowLabel = if (nl.xiro.xplorerv.data.UiLanguage.dutch) {
                "Laag ~${lowThreshold}%"
            } else {
                "Low ~${lowThreshold}%"
            }
            events += BatteryAlertEvent(lowThreshold, lowLabel, pct)
        }
        if (!firedCritical && previous > criticalThreshold && pct <= criticalThreshold) {
            firedCritical = true
            val criticalLabel = if (nl.xiro.xplorerv.data.UiLanguage.dutch) {
                "Kritiek ~${criticalThreshold}%"
            } else {
                "Critical ~${criticalThreshold}%"
            }
            events += BatteryAlertEvent(criticalThreshold, criticalLabel, pct)
        }
        return events
    }
}
