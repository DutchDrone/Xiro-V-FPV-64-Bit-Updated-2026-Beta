package nl.xiro.xplorerv.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import java.util.TimeZone

class AutoTimeSyncGateTest {
    @Test
    fun syncsOncePerConnectEpoch() {
        val gate = AutoTimeSyncGate()
        assertTrue(gate.onCameraReachable(enabled = true))
        assertFalse(gate.onCameraReachable(enabled = true))
        assertTrue(gate.alreadySyncedThisEpoch())
        gate.onCameraUnreachable()
        assertTrue(gate.onCameraReachable(enabled = true))
        assertFalse(gate.onCameraReachable(enabled = true))
    }

    @Test
    fun disabledToggleDoesNotConsumeFutureEpochIncorrectly() {
        val gate = AutoTimeSyncGate()
        assertFalse(gate.onCameraReachable(enabled = false))
        assertTrue(gate.onCameraReachable(enabled = true))
        assertFalse(gate.onCameraReachable(enabled = true))
        gate.onCameraUnreachable()
        assertTrue(gate.onCameraReachable(enabled = true))
    }

    @Test
    fun novatekDateAndTimeMatchManualSyncFormat() {
        val zone = TimeZone.getTimeZone("Europe/Amsterdam")
        val now = Date(1_767_000_000_000L)
        val date = NovatekTimeFormat.date(now, zone)
        val time = NovatekTimeFormat.time(now, zone)
        assertTrue(date.matches(Regex("""\d{4}-\d{2}-\d{2}""")))
        assertTrue(time.matches(Regex("""\d{2}:\d{2}:\d{2}""")))
        assertTrue(
            NovatekUrlBuilder.commandUrl("192.168.1.254", 3005, str = date)
                .startsWith("http://192.168.1.254/?custom=1&cmd=3005&str="),
        )
        assertTrue(
            NovatekUrlBuilder.commandUrl("192.168.1.254", 3006, str = time)
                .contains("&str="),
        )
    }
}
