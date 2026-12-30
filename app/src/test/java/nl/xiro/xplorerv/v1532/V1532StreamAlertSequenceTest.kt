package nl.xiro.xplorerv.v1532

import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.net.RtspUiState
import nl.xiro.xplorerv.telemetry.StreamAlertMachine
import nl.xiro.xplorerv.telemetry.StreamAlertObserver
import nl.xiro.xplorerv.telemetry.StreamAlertOutput
import nl.xiro.xplorerv.telemetry.StreamBannerLevel
import nl.xiro.xplorerv.ui.fpv.FpvHudFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V1532StreamAlertSequenceTest {
    private val defaults = AppSettings.defaults()

    @Test
    fun restartAfterLiveStaysLostUntilANewRenderedFrame() {
        val machine = StreamAlertMachine()
        val t0 = 20_000L
        val voices = mutableListOf<String>()
        var greens = 0

        fun step(now: Long, ui: RtspUiState, renderedAt: Long): StreamAlertOutput {
            val output = StreamAlertObserver.observe(
                machine = machine,
                ui = ui,
                nowMs = now,
                settings = defaults,
                heartbeatOk = true,
                dutch = true,
                lastRenderedFrameAtMs = renderedAt,
            )
            output.voicePhrase?.let { voices += it }
            if (output.banner == StreamBannerLevel.GREEN) greens += 1
            return output
        }

        val live = liveUi(t0)
        assertEquals(StreamBannerLevel.NONE, step(t0, live, t0).banner)

        val stopped = stoppedUi(lastRendered = t0, intentional = false)
        val connecting = connectingUi(lastRendered = t0)

        val duringStop = step(t0 + 400L, stopped, t0)
        assertEquals(StreamBannerLevel.RED, duringStop.banner)
        assertEquals("Beeld weg", duringStop.voicePhrase)
        assertTrue(duringStop.banner != StreamBannerLevel.GREEN)

        val duringConnect = step(t0 + 1_200L, connecting, t0)
        assertEquals(StreamBannerLevel.RED, duringConnect.banner)
        assertTrue(duringConnect.banner != StreamBannerLevel.GREEN)
        assertNull(duringConnect.voicePhrase)

        val stillGone = step(t0 + 2_400L, connecting, t0)
        assertEquals(StreamBannerLevel.RED, stillGone.banner)
        assertNull(stillGone.voicePhrase)
        assertTrue(stillGone.bannerText!!.startsWith("Beeld weg, opnieuw verbinden..."))

        val stillConnecting = step(t0 + 2_800L, connecting, t0)
        assertEquals(StreamBannerLevel.RED, stillConnecting.banner)
        assertNull(stillConnecting.voicePhrase)
        assertEquals(0, greens)

        val restored = step(t0 + 3_000L, liveUi(t0 + 3_000L), t0 + 3_000L)
        assertEquals(StreamBannerLevel.GREEN, restored.banner)
        assertEquals("Beeld hersteld", restored.voicePhrase)
        assertEquals(1, voices.count { it == "Beeld hersteld" })
        assertTrue(greens >= 1)
    }

    @Test
    fun intentionalBackgroundRecordAndDownloadStopsStaySilent() {
        listOf("background", "record toggle", "SD download").forEach { reason ->
            val machine = StreamAlertMachine()
            val t0 = 30_000L
            val outputs = mutableListOf<StreamAlertOutput>()

            fun step(now: Long, ui: RtspUiState, renderedAt: Long) {
                outputs += StreamAlertObserver.observe(
                    machine = machine,
                    ui = ui,
                    nowMs = now,
                    settings = defaults,
                    heartbeatOk = true,
                    dutch = true,
                    lastRenderedFrameAtMs = renderedAt,
                )
            }

            step(t0, liveUi(t0), t0)
            val stopped = stoppedUi(lastRendered = 0L, intentional = true)
            step(t0 + 500L, stopped, 0L)
            step(t0 + 1_500L, stopped, 0L)
            step(t0 + 2_500L, stopped, 0L)
            step(t0 + 3_000L, connectingUi(lastRendered = 0L).copy(wasLive = false, intentionalStop = false), 0L)
            step(t0 + 3_400L, liveUi(t0 + 3_400L), t0 + 3_400L)
            step(t0 + 3_800L, liveUi(t0 + 3_800L), t0 + 3_800L)

            outputs.forEach { output ->
                assertEquals("$reason banner", StreamBannerLevel.NONE, output.banner)
                assertNull("$reason voice", output.voicePhrase)
                assertFalse("$reason beep", output.beep)
                assertFalse("$reason vibrate", output.vibrate)
            }
        }
    }

    @Test
    fun dropGoesRedThenGreenExactlyOnce() {
        val machine = StreamAlertMachine()
        val t0 = 40_000L
        val banners = mutableListOf<StreamBannerLevel>()
        val voices = mutableListOf<String>()

        fun step(now: Long, lastRendered: Long, rendered: Boolean, state: String) {
            val ui = RtspUiState(
                playerState = state,
                wasLive = true,
                running = rendered || state == FpvHudFormat.PLAYER_CONNECTING,
                firstFrameRendered = rendered,
                lastFrameAt = if (rendered) lastRendered else 0L,
                lastRenderedFrameAt = lastRendered,
            )
            val output = StreamAlertObserver.observe(
                machine = machine,
                ui = ui,
                nowMs = now,
                settings = defaults,
                heartbeatOk = true,
                dutch = true,
                lastRenderedFrameAtMs = lastRendered,
            )
            banners += output.banner
            output.voicePhrase?.let { voices += it }
        }

        step(t0, t0, rendered = true, state = FpvHudFormat.PLAYER_LIVE)
        step(t0 + 800L, t0, rendered = true, state = FpvHudFormat.PLAYER_LIVE)
        assertEquals(StreamBannerLevel.NONE, banners.last())
        step(t0 + 1_200L, t0, rendered = true, state = FpvHudFormat.PLAYER_LIVE)
        assertEquals(StreamBannerLevel.YELLOW, banners.last())
        step(t0 + 2_500L, t0, rendered = false, state = FpvHudFormat.PLAYER_IDLE)
        assertEquals(StreamBannerLevel.RED, banners.last())
        step(t0 + 2_800L, t0, rendered = false, state = FpvHudFormat.PLAYER_CONNECTING)
        assertEquals(StreamBannerLevel.RED, banners.last())
        step(t0 + 3_200L, t0 + 3_200L, rendered = true, state = FpvHudFormat.PLAYER_LIVE)
        assertEquals(StreamBannerLevel.GREEN, banners.last())
        step(t0 + 3_400L, t0 + 3_400L, rendered = true, state = FpvHudFormat.PLAYER_LIVE)
        assertEquals(StreamBannerLevel.GREEN, banners.last())

        assertEquals(1, voices.count { it == "Beeld weg" })
        assertEquals(1, voices.count { it == "Beeld hersteld" })
        val redIndex = banners.indexOf(StreamBannerLevel.RED)
        val greenIndex = banners.indexOf(StreamBannerLevel.GREEN)
        assertTrue(redIndex >= 0 && greenIndex > redIndex)
        assertEquals(StreamBannerLevel.RED, banners[greenIndex - 1])
        assertFalse(banners.drop(greenIndex).contains(StreamBannerLevel.RED))
        assertEquals(1, voices.count { it == "Beeld hersteld" })
    }

    private fun liveUi(frameAt: Long) = RtspUiState(
        playerState = FpvHudFormat.PLAYER_LIVE,
        wasLive = true,
        running = true,
        firstFrameRendered = true,
        lastFrameAt = frameAt,
        lastRenderedFrameAt = frameAt,
        intentionalStop = false,
    )

    private fun stoppedUi(lastRendered: Long, intentional: Boolean) = RtspUiState(
        playerState = FpvHudFormat.PLAYER_IDLE,
        wasLive = !intentional,
        running = false,
        firstFrameRendered = false,
        lastFrameAt = 0L,
        lastRenderedFrameAt = lastRendered,
        intentionalStop = intentional,
    )

    private fun connectingUi(lastRendered: Long) = RtspUiState(
        playerState = FpvHudFormat.PLAYER_CONNECTING,
        wasLive = lastRendered > 0L,
        running = true,
        firstFrameRendered = false,
        lastFrameAt = 0L,
        lastRenderedFrameAt = lastRendered,
        intentionalStop = false,
    )
}
