package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.media.DownloadResume
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V1520HelpersTest {
    @Test
    fun liveSizeMapAndSharpPresetStayHonest() {
        assertEquals("1280×720", LiveSizeMap.pixels("0"))
        assertEquals("640×360", LiveSizeMap.pixels("3"))
        assertNull(LiveSizeMap.pixels("1"))
        assertEquals("0", StreamQuickPresets.ALL.first { it.id == "sharp" }.liveSizePar)
        assertEquals("563", StreamQuickPresets.ALL.first { it.id == "sharp" }.liveBitrateKbps)
        assertEquals(AdaptiveRung.SHARP_LOW.bitrateKbps, "375")
        assertEquals(AdaptiveRung.SHARP.liveSizePar, "0")
    }

    @Test
    fun liveSamplerNeverInventsFpsOrKbps() {
        assertNull(LiveStreamSampler.fpsFromFrameTimes(longArrayOf(10L), 1))
        val fps = LiveStreamSampler.fpsFromFrameTimes(longArrayOf(0L, 33L, 66L), 3)
        assertTrue(fps != null && fps > 20f)
        assertNull(LiveStreamSampler.bytesPerSec(0L, 1000L, 100L))
        assertEquals(2000L, LiveStreamSampler.bytesPerSec(0L, 1000L, 500L))
        assertEquals(16000, LiveStreamSampler.bitrateBps(2000L))
        assertEquals(2000, SdpBandwidth.asKbps("v=0\nb=AS:2000\n"))
        assertTrue(LiveEdgeCatchUp.isStallGap(1001L))
        assertFalse(LiveEdgeCatchUp.isStallGap(1000L))
    }

    @Test
    fun serviceRecoveryKeepsSiblingsUp() {
        assertTrue(ServiceRecovery.siblingsStayUp(RecoveryEvent.RTSP_FREEZE, LinkService.RTSP))
        assertTrue(ServiceRecovery.siblingsStayUp(RecoveryEvent.HTTP_TIMEOUT, LinkService.HTTP))
        assertTrue(ServiceRecovery.siblingsStayUp(RecoveryEvent.UDP_STALE, LinkService.UDP))
        assertFalse(ServiceRecovery.restarts(RecoveryEvent.RTSP_STALL, LinkService.HTTP))
        assertFalse(ServiceRecovery.restarts(RecoveryEvent.RTSP_STALL, LinkService.UDP))
        assertTrue(ServiceRecovery.restarts(RecoveryEvent.NETWORK_EPOCH, LinkService.HTTP))
        assertTrue(ServiceRecovery.restarts(RecoveryEvent.NETWORK_EPOCH, LinkService.RTSP))
        assertTrue(ServiceRecovery.restarts(RecoveryEvent.NETWORK_EPOCH, LinkService.UDP))
    }

    @Test
    fun fileListParserReadsStreamWithoutHugeString() {
        val xml = """
            <LIST>
              <ALLFile>
                <File>
                  <NAME>2014_0101_000202_003.MOV</NAME>
                  <FPATH>A:\DCIM\2014_0101_000202_003.MOV</FPATH>
                  <SIZE>123</SIZE>
                  <TIME>2014/01/01 00:02:02</TIME>
                </File>
              </ALLFile>
            </LIST>
        """.trimIndent()
        val parsed = NovatekFileListParser.parse(ByteArrayInputStream(xml.toByteArray()))
        assertTrue(parsed.error ?: "ok", parsed.wellFormed)
        assertEquals(1, parsed.files.size)
        assertEquals("2014_0101_000202_003.MOV", parsed.files.first().name)
    }

    @Test
    fun downloadResumeRestartsWhenValidatorsOrRangeChange() {
        val stored = DownloadResume.Validators(etag = "\"abc\"", lastModified = "Wed, 01 Jan 2020 00:00:00 GMT")
        assertEquals(
            DownloadResume.Decision.APPEND,
            DownloadResume.decide(0L, 200, null, stored, "\"abc\"", stored.lastModified),
        )
        assertEquals(
            DownloadResume.Decision.RESTART,
            DownloadResume.decide(100L, 200, null, stored, "\"abc\"", stored.lastModified),
        )
        assertEquals(
            DownloadResume.Decision.APPEND,
            DownloadResume.decide(100L, 206, "bytes 100-199/200", stored, "\"abc\"", stored.lastModified),
        )
        assertEquals(
            DownloadResume.Decision.RESTART,
            DownloadResume.decide(100L, 206, "bytes 100-199/200", stored, "\"changed\"", stored.lastModified),
        )
        assertEquals(
            DownloadResume.Decision.RESTART,
            DownloadResume.decide(100L, 206, "bytes 0-199/200", stored, "\"abc\"", stored.lastModified),
        )
    }

    @Test
    fun lowLatencyTimeoutAndDefaultStayGuarded() {
        assertEquals(4_000L, LowLatencyPlayback.RTSP_TIMEOUT_MS)
        assertFalse(nl.xiro.xplorerv.data.AppSettings.defaults().decoderLowLatency)
        assertFalse(nl.xiro.xplorerv.data.AppSettings.defaults().photoAutoModeSwitch)
        assertEquals("0", nl.xiro.xplorerv.data.AppSettings.defaults().photoModePar)
    }
}
