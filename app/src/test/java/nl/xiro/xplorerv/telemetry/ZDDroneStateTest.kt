package nl.xiro.xplorerv.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZDDroneStateTest {
    @Test
    fun unconfirmedStateShowsDashForEveryField() {
        val state = ZDDroneState.unconfirmed()
        assertFalse(state.offsetsConfirmed)
        val rows = state.displayRows()
        assertTrue(rows.size >= 30)
        rows.forEach { (label, value) ->
            assertEquals("veld $label moet eerlijk leeg blijven", "—", value)
        }
        val labels = rows.map { it.first }
        assertTrue(labels.contains("Huidige GPS lat"))
        assertTrue(labels.contains("Start GPS lon"))
        assertTrue(labels.contains("Doel GPS lat"))
        assertTrue(labels.contains("GPS-kwaliteit"))
        assertTrue(labels.contains("Satellieten"))
        assertTrue(labels.contains("Barometrische hoogte boven grond"))
        assertTrue(labels.contains("Doelhoogte"))
        assertTrue(labels.contains("Koers / heading"))
        assertTrue(labels.contains("Pitch"))
        assertTrue(labels.contains("Roll"))
        assertTrue(labels.contains("Gefilterde X-snelheid"))
        assertTrue(labels.contains("Acculading"))
        assertTrue(labels.contains("Flightcontroller-spanning"))
        assertTrue(labels.contains("Gimbalstatus"))
        assertTrue(labels.contains("Gimbal-cirkelradius"))
        assertTrue(labels.contains("Vliegstand / gear"))
        assertTrue(labels.contains("Motor-lock"))
        assertTrue(labels.contains("Remote-alarm"))
        assertTrue(labels.contains("Taaknummer"))
        assertTrue(labels.contains("Geüploade waypoints"))
    }

    @Test
    fun filledValuesStillDisplayAsDashUntilOffsetsConfirmed() {
        val filled = ZDDroneState(
            currentLocation = GpsFix(52.37, 4.90),
            power = 90,
            voltage = 15.8,
            headingAngle = 12.5f,
            offsetsConfirmed = false,
        )
        filled.displayRows().forEach { (_, value) ->
            assertEquals("—", value)
        }
    }
}
