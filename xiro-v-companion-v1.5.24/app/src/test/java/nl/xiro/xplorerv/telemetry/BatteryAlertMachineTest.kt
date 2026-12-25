package nl.xiro.xplorerv.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryAlertMachineTest {
    @Test
    fun firesOnceWhenCrossingThirtyAndTwenty() {
        val machine = BatteryAlertMachine()
        assertTrue(machine.onSample(44, stale = false, listening = true).isEmpty())
        val low = machine.onSample(30, stale = false, listening = true)
        assertEquals(listOf("Laag ~30%"), low.map { it.label })
        assertTrue(machine.onSample(29, stale = false, listening = true).isEmpty())
        val critical = machine.onSample(20, stale = false, listening = true)
        assertEquals(listOf("Kritiek ~20%"), critical.map { it.label })
        assertTrue(machine.onSample(19, stale = false, listening = true).isEmpty())
    }

    @Test
    fun noisyFramesDoNotSpamAndHysteresisResetsAfterRise() {
        val machine = BatteryAlertMachine()
        machine.onSample(31, stale = false, listening = true)
        assertEquals(1, machine.onSample(30, stale = false, listening = true).size)
        assertTrue(machine.onSample(31, stale = false, listening = true).isEmpty())
        assertTrue(machine.onSample(30, stale = false, listening = true).isEmpty())
        machine.onSample(36, stale = false, listening = true)
        assertEquals("Laag ~30%", machine.onSample(30, stale = false, listening = true).single().label)
    }

    @Test
    fun staleOrMissingTelemetryNeverFires() {
        val machine = BatteryAlertMachine()
        machine.onSample(44, stale = false, listening = true)
        assertTrue(machine.onSample(20, stale = true, listening = true).isEmpty())
        assertTrue(machine.onSample(20, stale = false, listening = false).isEmpty())
        assertTrue(machine.onSample(null, stale = false, listening = true).isEmpty())
        machine.resetSession()
        assertTrue(machine.onSample(20, stale = false, listening = true).isEmpty())
    }
}
