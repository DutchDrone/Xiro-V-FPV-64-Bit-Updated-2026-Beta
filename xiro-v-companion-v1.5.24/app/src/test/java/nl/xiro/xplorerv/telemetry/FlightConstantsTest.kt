package nl.xiro.xplorerv.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FlightConstantsTest {
    @Test
    fun recoveredFrameLengthsMatchApkConstants() {
        assertEquals(98, FlightConstants.FLIGHT_STATE_DATA_LEN)
        assertEquals(21, FlightConstants.FLIGHT_INFO_DATA_LEN)
        assertEquals(25, FlightConstants.SERIAL_NUMBER_DATA_LEN)
        assertEquals(5, FlightConstants.NAVI_ACK_DATA_LEN)
        assertEquals(5, FlightConstants.REMOTE_CONTROL_ACK_DATA_LEN)
        assertEquals(5, FlightConstants.PTZ_FPV_ACK_DATA_LEN)
    }

    @Test
    fun hjHypothesisIsTaggedAndNotAProtocolFact() {
        assertEquals(1, FlightConstants.HJ_HYPOTHESIS_OFFSET)
        assertEquals(99, FlightConstants.HJ_HYPOTHESIS_SKIP)
        assertTrue(FlightConstants.OFFSETS_UNCONFIRMED_NOTICE.contains("blijven —"))
        assertTrue(FlightConstants.KNOWN_FRAME_LENGTHS.contains(98))
        assertTrue(FlightConstants.KNOWN_FRAME_LENGTHS.contains(99))
    }
}
