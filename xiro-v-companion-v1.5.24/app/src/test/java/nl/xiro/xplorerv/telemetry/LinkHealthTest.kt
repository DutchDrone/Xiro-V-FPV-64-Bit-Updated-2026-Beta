package nl.xiro.xplorerv.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LinkHealthTest {
    @Before
    fun reset() {
        LinkEventLog.resetForTests()
    }

    @Test
    fun udpGapsUnderOneSecondAreNotStale() {
        assertFalse(LinkHealth.udpIsStale(400))
        assertFalse(LinkHealth.udpIsStale(1000))
        assertFalse(LinkHealth.udpLooksDropped(465))
        assertTrue(LinkHealth.udpIsStale(1501))
        assertTrue(LinkHealth.udpIsStale(null))
    }

    @Test
    fun backoffIsBoundedAndTcp6660CloseIsExpected() {
        assertEquals(1000L, LinkHealth.backoffMs(0))
        assertEquals(2000L, LinkHealth.backoffMs(1))
        assertEquals(4000L, LinkHealth.backoffMs(2))
        assertEquals(8000L, LinkHealth.backoffMs(3))
        assertEquals(15000L, LinkHealth.backoffMs(4))
        assertEquals(15000L, LinkHealth.backoffMs(8))
        assertTrue(LinkHealth.isExpectedTcp6660Close(6660))
        assertFalse(LinkHealth.isExpectedTcp6660Close(6666))
        assertFalse(LinkHealth.nextAutoTransport(false, 0))
        assertTrue(LinkHealth.nextAutoTransport(false, 1))
        assertFalse(LinkHealth.nextAutoTransport(true, 2))
    }

    @Test
    fun dropLogKeepsReasonWithoutGps() {
        LinkEventLog.record("rtsp", "drop", "RTSP bleef bufferen")
        LinkEventLog.record("udp6800", "drop", "geen frame sinds 1600 ms")
        LinkEventLog.record("tcp6660", "reconnect", "peer sloot TCP 6660")
        val text = LinkEventLog.render()
        assertTrue(text.contains("RTSP bleef bufferen"))
        assertTrue(text.contains("UDP drops 1"))
        assertTrue(text.contains("TCP 6660 reconnects 1"))
        assertFalse(text.contains("52.373"))
        assertEquals(1, LinkEventLog.rtspDrops.get())
    }
}
