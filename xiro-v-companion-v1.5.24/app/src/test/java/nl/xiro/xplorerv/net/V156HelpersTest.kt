package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.telemetry.LinkHealth
import nl.xiro.xplorerv.ui.fpv.PreviewZoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V156HelpersTest {
    @Test
    fun previewZoomClampsToOneThroughFourAndResets() {
        assertEquals(1.0f, PreviewZoom.clamp(0.2f), 0.0001f)
        assertEquals(4.0f, PreviewZoom.clamp(9f), 0.0001f)
        assertEquals(2.0f, PreviewZoom.applyPinch(1f, 2f), 0.0001f)
        assertEquals(4.0f, PreviewZoom.applyPinch(3f, 2f), 0.0001f)
        assertEquals(1.0f, PreviewZoom.RESET, 0.0001f)
        assertEquals("1×", PreviewZoom.label(1f))
        assertEquals("4×", PreviewZoom.label(8f))
    }

    @Test
    fun autoTransportPrefersUdpThenFallsBackToTcp() {
        assertFalse(LinkHealth.nextAutoTransport(false, 0))
        assertTrue(LinkHealth.nextAutoTransport(false, 1))
        assertFalse(LinkHealth.nextAutoTransport(true, 2))
        assertTrue(LinkHealth.nextAutoTransport(false, 3))
    }

    @Test
    fun streamStatsPillFormatsResolutionFpsBitrateDropsAndTransport() {
        val low = StreamStatsSnapshot(640, 360, 30f, 800_000, 2, "UDP")
        assertEquals("640×360 · 30 fps · 800 kbps · drop 2 · UDP", low.pill())
        val high = StreamStatsSnapshot(1280, 720, 30f, 2_000_000, 0, "TCP")
        assertTrue(high.pill().contains("2.0 Mbps"))
        assertTrue(high.pill().contains("TCP"))
        assertEquals("— kbps", StreamStatsSnapshot.formatBitrate(null))
    }

    @Test
    fun mockSdpSpsParsesWidthHeightProfileLevelRefAndVuiTiming() {
        val sdp = """
            v=0
            a=tool:LIVE555 Streaming Media v2013.07.03
            m=video 0 RTP/AVP 96
            b=AS:2000
            a=rtpmap:96 H264/90000
            a=fmtp:96 packetization-mode=1;profile-level-id=4D001F;sprop-parameter-sets=Z00AH42kBQF/ywBA,aO48gA==
        """.trimIndent()
        val sps = H264SpsParser.parseSdp(sdp)
        assertEquals(null, sps.parseNote)
        assertEquals(640, sps.width)
        assertEquals(360, sps.height)
        assertEquals("Main", sps.profileName)
        assertEquals("3.1", sps.levelLabel)
        assertEquals(1, sps.maxNumRefFrames)
        assertEquals(false, sps.vuiTimingPresent)
        assertTrue(sps.summary().contains("640×360"))
        assertTrue(sps.summary().contains("VUI timing: 0"))
    }

    @Test
    fun extraCommandFormattingStaysHonestAndUnconfirmed() {
        assertTrue(CameraExtraFormat.digitalZoom("2", dutch = false).contains("2031"))
        assertTrue(CameraExtraFormat.digitalZoom("2", dutch = false).contains("unconfirmed"))
        assertTrue(CameraExtraFormat.antiFlicker("1", dutch = false).contains("3080=1"))
        assertTrue(CameraExtraFormat.antiFlicker("1", dutch = true).contains("60 Hz?"))
        assertTrue(CameraExtraFormat.photoInMovie("-13", dutch = false).contains("Status=-13"))
        assertTrue(CameraExtraFormat.proImage(2033, "1", dutch = false).contains("2033"))
        assertTrue(CameraExtraFormat.proImage(2030, "0", dutch = true).contains("ISO"))
        assertTrue(CameraExtraFormat.proImage(2032, "0", dutch = false).contains("2032"))
        assertTrue(CameraExtraFormat.proImage(2034, "1", dutch = false).contains("2034"))
        assertTrue(CameraExtraFormat.proImage(2035, "0", dutch = false).contains("2035"))
        assertTrue(CameraExtraFormat.proImage(1020, "2", dutch = false).contains("1020"))
        assertTrue(NovatekCommands.label(2017, dutch = false).contains("2017"))
        assertTrue(NovatekCommands.label(3080, dutch = true).contains("3080"))
    }

    @Test
    fun recordCapacityUses2009SecondsAnd3017Bytes() {
        assertEquals("32", RecordCapacity.remainingMinutes(1920))
        assertEquals("1.0", RecordCapacity.remainingMinutes(60))
        val note = RecordCapacity.cardNote(1920, 7131168768, "1500", dutch = false)
        assertTrue(note.contains("cmd=2009 remaining: 1920 s"))
        assertTrue(note.contains("cmd=3017 free"))
        assertNotNull(RecordCapacity.sdEstimateSeconds(7131168768, "1500"))
    }

    @Test
    fun englishAndDutchStringNamesMatch() {
        val en = stringNames(resolveStrings("values/strings.xml"))
        val nl = stringNames(resolveStrings("values-nl/strings.xml"))
        assertEquals(en, nl)
        assertTrue(en.contains("camera_digital_zoom"))
        assertTrue(en.contains("diagnose_bundle"))
        assertTrue(en.contains("res_480p120"))
        assertFalse(en.any { it.contains("flash_button") })
    }

    @Test
    fun streamQuickPresetsStayUnconfirmedAndCombined() {
        assertEquals(listOf("range", "balanced", "sharp"), StreamQuickPresets.ALL.map { it.id })
        assertEquals("3", StreamQuickPresets.ALL.first { it.id == "range" }.liveSizePar)
        assertEquals("2", StreamQuickPresets.ALL.first { it.id == "balanced" }.liveSizePar)
        assertEquals("0", StreamQuickPresets.ALL.first { it.id == "balanced" }.fallbackLiveSizePar)
        assertEquals("0", StreamQuickPresets.ALL.first { it.id == "sharp" }.liveSizePar)
        assertEquals("188", StreamQuickPresets.ALL.first { it.id == "range" }.liveBitrateKbps)
        assertEquals("375", StreamQuickPresets.ALL.first { it.id == "balanced" }.liveBitrateKbps)
        assertEquals("563", StreamQuickPresets.ALL.first { it.id == "sharp" }.liveBitrateKbps)
        assertEquals(3, StreamQuickPresets.ALL.map { it.liveBitrateKbps }.toSet().size)
        assertTrue(StreamQuickPresets.ALL.first { it.id == "sharp" }.labelEn.contains("1280×720"))
        assertTrue(StreamQuickPresets.ALL.first { it.id == "range" }.labelNl.contains("640×360"))
        assertTrue(StreamQuickPresets.ALL.first { it.id == "range" }.labelNl.contains("188 KB/s"))
        assertTrue(StreamQuickPresets.ALL.first { it.id == "balanced" }.labelNl.contains("375 KB/s"))
        assertTrue(StreamQuickPresets.ALL.first { it.id == "sharp" }.labelNl.contains("563 KB/s"))
        assertTrue(StreamQuickPresets.ALL.first { it.id == "range" }.labelEn.contains("1.5 Mbps"))
        assertTrue(StreamQuickPresets.ALL.first { it.id == "balanced" }.labelEn.contains("3.0 Mbps"))
        assertTrue(StreamQuickPresets.ALL.first { it.id == "sharp" }.labelEn.contains("4.5 Mbps"))
    }

    private fun resolveStrings(relative: String): File {
        val candidates = listOf(
            File("src/main/res/$relative"),
            File("app/src/main/res/$relative"),
            File("/agent/repos/tmp-4084db875ad21c72/app/src/main/res/$relative"),
        )
        return candidates.first { it.isFile }
    }

    private fun stringNames(file: File): Set<String> {
        val regex = Regex("""<string name="([^"]+)"""")
        return regex.findAll(file.readText()).map { it.groupValues[1] }.toSet()
    }
}
