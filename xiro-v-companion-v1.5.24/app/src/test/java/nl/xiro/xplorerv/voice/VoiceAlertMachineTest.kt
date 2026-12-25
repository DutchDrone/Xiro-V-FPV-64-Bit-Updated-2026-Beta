package nl.xiro.xplorerv.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceAlertMachineTest {
    @Test
    fun unknownStatesStaySilent() {
        val machine = VoiceAlertMachine()
        val spoken = machine.onSample(
            VoiceAlertSample(nowMs = 1_000, dutch = true),
        )
        assertTrue(spoken.isEmpty())
    }

    @Test
    fun gpsModeratePoorLostRestoredWithCooldown() {
        val machine = VoiceAlertMachine(cooldownMs = 18_000)
        machine.onSample(okGps(1_000))
        val moderate = machine.onSample(gps(2_000, b23 = 6, safe = false))
        assertEquals("GPS-signaal matig", moderate.single().phrase)
        val stillModerate = machine.onSample(gps(3_000, b23 = 6, safe = false))
        assertTrue(stillModerate.isEmpty())
        val poorSoon = machine.onSample(gps(4_000, b23 = 3, safe = false))
        assertTrue(poorSoon.isEmpty())
        machine.onSample(gps(5_000, b23 = 6, safe = false))
        val poorLater = machine.onSample(gps(21_000, b23 = 3, safe = false))
        assertEquals("GPS-signaal slecht", poorLater.single().phrase)
        val lost = machine.onSample(gpsLost(40_000))
        assertEquals("GPS-signaal weg", lost.single().phrase)
        val restored = machine.onSample(okGps(41_000))
        assertEquals("GPS-signaal hersteld", restored.single().phrase)
    }

    @Test
    fun linkModeratePoorLostRestored() {
        val machine = VoiceAlertMachine(cooldownMs = 18_000)
        machine.onSample(linkOk(1_000))
        val moderate = machine.onSample(linkOk(2_000).copy(adaptiveSteppedDown = true))
        assertEquals("Verbinding matig", moderate.single().phrase)
        val poor = machine.onSample(linkOk(21_000).copy(rssiDbm = -82))
        assertEquals("Verbinding slecht", poor.single().phrase)
        val lost = machine.onSample(linkOk(40_000).copy(playerLive = false, playerLost = true))
        assertEquals("Verbinding verbroken", lost.single().phrase)
        val restored = machine.onSample(linkOk(41_000))
        assertEquals("Verbinding hersteld", restored.single().phrase)
    }

    @Test
    fun batteryThresholdsAndUnknownSilent() {
        val machine = VoiceAlertMachine()
        assertTrue(machine.onSample(VoiceAlertSample(1_000, dutch = true, batteryFresh = false, batteryPct = 10)).isEmpty())
        machine.onSample(battery(2_000, 40))
        assertEquals("Accu 30 procent", machine.onSample(battery(3_000, 30)).single().phrase)
        assertEquals("Accu 20 procent", machine.onSample(battery(22_000, 20)).single().phrase)
        assertEquals("Let op, accu kritiek", machine.onSample(battery(41_000, 15)).single().phrase)
        assertEquals("Let op, accu kritiek", machine.onSample(battery(60_000, 10)).single().phrase)
    }

    @Test
    fun sdLowCriticalMissingAndUnknownSilent() {
        val machine = VoiceAlertMachine()
        assertTrue(machine.onSample(VoiceAlertSample(1_000, dutch = false, freeSdBytes = null)).isEmpty())
        machine.onSample(sd(2_000, 2_000_000_000L))
        assertEquals("SD card almost full", machine.onSample(sd(3_000, 1_000_000_000L)).single().phrase)
        assertEquals("SD card critically low", machine.onSample(sd(22_000, 100_000_000L)).single().phrase)
        assertEquals("SD card full or missing", machine.onSample(sd(41_000, -1L)).single().phrase)
        assertEquals("Camera error", machine.onSample(sd(60_000, 2_000_000_000L).copy(cameraWriteFailed = true)).single().phrase)
    }

    private fun okGps(now: Long) = gps(now, b23 = 8, safe = true)

    private fun gps(now: Long, b23: Int, safe: Boolean) = VoiceAlertSample(
        nowMs = now,
        dutch = true,
        gpsListening = true,
        gpsStale = false,
        gpsHasFrame = true,
        gpsCoordsValid = true,
        gpsB23 = b23,
        gpsSafe = safe,
    )

    private fun gpsLost(now: Long) = VoiceAlertSample(
        nowMs = now,
        dutch = true,
        gpsListening = true,
        gpsStale = true,
        gpsHasFrame = false,
        gpsCoordsValid = false,
    )

    private fun linkOk(now: Long) = VoiceAlertSample(
        nowMs = now,
        dutch = true,
        wasLive = true,
        playerLive = true,
        udpStale = false,
        heartbeatOk = true,
        rssiDbm = -50,
    )

    private fun battery(now: Long, pct: Int) = VoiceAlertSample(
        nowMs = now,
        dutch = true,
        batteryFresh = true,
        batteryPct = pct,
    )

    private fun sd(now: Long, bytes: Long) = VoiceAlertSample(
        nowMs = now,
        dutch = false,
        freeSdBytes = bytes,
    )
}
