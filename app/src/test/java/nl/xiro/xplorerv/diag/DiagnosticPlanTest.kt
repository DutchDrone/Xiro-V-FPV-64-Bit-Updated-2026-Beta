package nl.xiro.xplorerv.diag

import nl.xiro.xplorerv.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticPlanTest {
    @Test
    fun defaultsProbeRealXplorerVAndSkipFourKRepeaterAnd7088() {
        val settings = AppSettings.defaults()
        assertFalse(settings.probeFourKRepeater)
        assertFalse(settings.probeTcp7088)
        val http = DiagnosticPlan.httpTargets(settings)
        assertTrue(http.any { it.url == "http://192.168.2.254/index.htm" && it.maxBodyChars == 16384 })
        assertTrue(http.any { it.url.contains("192.168.1.254") })
        assertFalse(http.any { it.url.contains("192.168.1.3") })
        val tcp = DiagnosticPlan.tcpTargets(settings)
        assertTrue(tcp.any { it.host == "192.168.2.254" && it.port == 6666 })
        assertTrue(tcp.any { it.host == "192.168.2.254" && it.port == 6662 })
        assertTrue(tcp.any { it.host == "192.168.2.254" && it.port == 6660 })
        assertFalse(tcp.any { it.port == 7088 })
        assertFalse(tcp.any { it.host == "192.168.1.3" })
        val udp = DiagnosticPlan.udpTargets(settings)
        assertFalse(udp.any { it.port == 7088 })
        assertFalse(udp.any { it.host == "192.168.1.3" })
    }

    @Test
    fun optInEnablesRepeaterAnd7088() {
        val settings = AppSettings.defaults().copy(probeFourKRepeater = true, probeTcp7088 = true)
        assertTrue(DiagnosticPlan.httpTargets(settings).any { it.url.contains("192.168.1.3") })
        assertTrue(DiagnosticPlan.tcpTargets(settings).any { it.port == 7088 })
        assertTrue(DiagnosticPlan.tcpTargets(settings).any { it.host == "192.168.1.3" })
        assertEquals(16384, DiagnosticPlan.INDEX_HTM_MAX_CHARS)
    }

    @Test
    fun diagnosticHeaderMentionsPassiveUdp6800AndUnconfirmedDashes() {
        val report = DiagnosticReport.render(
            listOf(DiagnosticEntry(0L, "INFO", "start", "ok")),
        )
        assertTrue(report.contains("passieve UDP 6800-telemetrie is actief"))
        assertTrue(report.contains("hoogte, satellieten, pitch/roll, snelheid"))
        assertTrue(report.contains("blijven — of kandidaat"))
        assertTrue(report.contains("UDP stale-drempel 1,5 s"))
        assertTrue(report.contains("TCP 6660 peer-close is normaal"))
        assertFalse(report.contains("niet beschikbaar"))
        assertFalse(report.contains("packed APK"))
    }
}
