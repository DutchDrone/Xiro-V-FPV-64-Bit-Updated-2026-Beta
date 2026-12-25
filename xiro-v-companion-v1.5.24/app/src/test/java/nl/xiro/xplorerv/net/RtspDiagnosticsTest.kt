package nl.xiro.xplorerv.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RtspDiagnosticsTest {
    @Test
    fun parsesRtspUrlWithDefaultPort() {
        val parts = RtspDiagnostics.parseUrl("rtsp://192.168.1.254/xxx.mov")
        assertNotNull(parts)
        assertEquals("192.168.1.254", parts!!.host)
        assertEquals(554, parts.port)
        assertEquals("/xxx.mov", parts.path)
    }

    @Test
    fun rejectsNonRtspUrl() {
        assertNull(RtspDiagnostics.parseUrl("http://192.168.1.254/xxx.mov"))
        assertNull(RtspDiagnostics.parseUrl("not a url"))
    }

    @Test
    fun buildsOptionsRequest() {
        val parts = RtspDiagnostics.parseUrl("rtsp://192.168.1.254:554/xxx.mov")!!
        val request = RtspDiagnostics.buildRequest("OPTIONS", parts, 1)
        assertTrue(request.startsWith("OPTIONS rtsp://192.168.1.254:554/xxx.mov RTSP/1.0\r\n"))
        assertTrue(request.contains("CSeq: 1\r\n"))
        assertTrue(request.endsWith("\r\n\r\n"))
    }

    @Test
    fun parsesOptionsResponseAndFormatsDiagnostic() {
        val raw = """
            RTSP/1.0 200 OK
            CSeq: 1
            Public: OPTIONS, DESCRIBE, SETUP, PLAY, TEARDOWN
            Server: Novatek
        """.trimIndent().replace("\n", "\r\n") + "\r\n\r\n"
        val parsed = RtspDiagnostics.parseResponse(raw)
        assertEquals(200, parsed.statusCode)
        assertEquals("OK", parsed.reason)
        assertEquals("1", parsed.headers["CSeq"])
        assertTrue(parsed.headers["Public"]!!.contains("DESCRIBE"))

        val formatted = RtspDiagnostics.formatDiagnostic(
            method = "OPTIONS",
            url = "rtsp://192.168.1.254:554/xxx.mov",
            latencyMs = 42,
            parsed = parsed,
            error = null,
        )
        assertTrue(formatted.contains("OPTIONS rtsp://192.168.1.254:554/xxx.mov"))
        assertTrue(formatted.contains("Latency: 42 ms"))
        assertTrue(formatted.contains("RTSP/1.0 200 OK"))
        assertTrue(formatted.contains("Public:"))
    }

    @Test
    fun emptyAndInvalidResponsesStayHonest() {
        val empty = RtspDiagnostics.parseResponse("")
        assertNull(empty.statusCode)
        assertNotNull(empty.parseNote)

        val invalid = RtspDiagnostics.parseResponse("HTTP/1.1 200 OK\r\n\r\n")
        assertNull(invalid.statusCode)
        assertNotNull(invalid.parseNote)

        val formatted = RtspDiagnostics.formatDiagnostic(
            method = "OPTIONS",
            url = "rtsp://192.168.1.254:554/xxx.mov",
            latencyMs = 2000,
            parsed = null,
            error = "SocketTimeoutException: timeout",
        )
        assertTrue(formatted.contains("SocketTimeoutException"))
        assertTrue(formatted.contains("2000 ms"))
    }

    @Test
    fun parsesDescribeWithSdpBody() {
        val raw = "RTSP/1.0 200 OK\r\nCSeq: 2\r\nContent-Type: application/sdp\r\nContent-Length: 9\r\n\r\nv=0\r\no=-"
        val parsed = RtspDiagnostics.parseResponse(raw)
        assertEquals(200, parsed.statusCode)
        assertTrue(parsed.body.contains("v=0"))
    }
}
