package nl.xiro.xplorerv.telemetry

import nl.xiro.xplorerv.ui.fpv.AlertSeverity
import nl.xiro.xplorerv.ui.fpv.HudAlertEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryDrainHysteresisTest {
    @Test
    fun drainFromFullToFifteenFiresWarningThenCriticalOnceEach() {
        val machine = BatteryAlertMachine()
        val fired = mutableListOf<Int>()
        var previousHud = AlertSeverity.NORMAL
        for (pct in 100 downTo 15) {
            val events = machine.onSample(pct, stale = false, listening = true)
            fired += events.map { it.threshold }
            val hud = HudAlertEvaluator.batterySeverity(pct)
            if (pct == 30) {
                assertEquals(AlertSeverity.WARNING, hud)
                assertTrue(previousHud == AlertSeverity.NORMAL)
            }
            if (pct == 20) {
                assertEquals(AlertSeverity.CRITICAL, hud)
                assertTrue(HudAlertEvaluator.batteryShouldBlink(hud))
            }
            previousHud = hud
        }
        assertEquals(listOf(30, 20), fired)
        assertTrue(machine.onSample(15, stale = false, listening = true).isEmpty())
        assertTrue(machine.onSample(14, stale = false, listening = true).isEmpty())
    }

    @Test
    fun recoveryAboveHysteresisRearmsBothThresholds() {
        val machine = BatteryAlertMachine()
        machine.onSample(40, stale = false, listening = true)
        assertEquals(30, machine.onSample(30, stale = false, listening = true).single().threshold)
        assertEquals(20, machine.onSample(20, stale = false, listening = true).single().threshold)
        machine.onSample(24, stale = false, listening = true)
        assertTrue(
            "24% is not more than 5% above 20%, so critical must stay latched",
            machine.onSample(20, stale = false, listening = true).isEmpty(),
        )
        machine.onSample(26, stale = false, listening = true)
        assertEquals(
            "26% is more than 5% above 20%, so critical must re-arm",
            20,
            machine.onSample(20, stale = false, listening = true).single().threshold,
        )
        machine.onSample(36, stale = false, listening = true)
        assertEquals(30, machine.onSample(30, stale = false, listening = true).single().threshold)
        machine.onSample(26, stale = false, listening = true)
        assertEquals(20, machine.onSample(19, stale = false, listening = true).single().threshold)
    }

    @Test
    fun firstSampleNeverFiresEvenIfAlreadyCritical() {
        val machine = BatteryAlertMachine()
        assertTrue(machine.onSample(12, stale = false, listening = true).isEmpty())
        assertEquals(AlertSeverity.CRITICAL, HudAlertEvaluator.batterySeverity(12))
        machine.resetSession()
        assertTrue(machine.onSample(12, stale = false, listening = true).isEmpty())
    }
}
