package nl.xiro.xplorerv.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoCaptureTest {
    private fun result(
        code: Int? = 200,
        error: String? = null,
        latencyMs: Long = 40,
        body: String? = "<Function><Cmd>1001</Cmd><Status>0</Status></Function>",
    ) = HttpProbeResult(
        url = "http://192.168.1.254/?custom=1&cmd=1001",
        success = error == null && code in 200..299,
        code = code,
        body = body,
        contentType = "text/xml",
        latencyMs = latencyMs,
        error = error,
    )

    @Test
    fun idleUses1001AndRecordingUses2017() {
        assertEquals(1001, PhotoCapture.command(recording = false, transitioning = false))
        assertEquals(2017, PhotoCapture.command(recording = true, transitioning = false))
        assertEquals(1001, PhotoCapture.command(recording = true, transitioning = true))
    }

    @Test
    fun photoTimeoutIsAtLeastEightSeconds() {
        assertEquals(8_000, PhotoCapture.timeoutMs(2_000))
        assertEquals(12_000, PhotoCapture.timeoutMs(12_000))
    }

    @Test
    fun missingStatusIsNotSuccess() {
        assertFalse(PhotoCapture.succeeded(result(), null))
        assertFalse(PhotoCapture.succeeded(result(), ""))
        assertTrue(PhotoCapture.succeeded(result(), "0"))
        assertFalse(PhotoCapture.succeeded(result(), "-13"))
        val missing = PhotoCapture.resultMessage(1001, result(), null, dutch = true)
        assertTrue(missing.contains("geen Novatek Status"))
        assertTrue(missing.contains("Geen succes aangenomen"))
    }

    @Test
    fun rejectedStatusTimeoutAndGateStayVisible() {
        val rejected = PhotoCapture.resultMessage(1001, result(), "-13", dutch = false)
        assertTrue(rejected.contains("Status=-13"))
        assertTrue(rejected.contains("Success is not assumed"))

        val timeout = PhotoCapture.resultMessage(
            1001,
            result(code = null, error = "timeout", latencyMs = 8_000, body = null),
            null,
            dutch = true,
        )
        assertTrue(timeout.contains("time-out"))
        assertTrue(timeout.contains("8000"))

        val gate = PhotoCapture.resultMessage(
            1001,
            result(code = null, error = "drone Wi-Fi not confirmed", body = null),
            null,
            dutch = false,
        )
        assertTrue(gate.contains("drone Wi-Fi not confirmed"))
    }

    @Test
    fun fallbackTo2017OnlyAfterFailed1001WhileRecording() {
        assertTrue(
            PhotoCapture.shouldFallbackTo2017(
                attemptedCmd = 1001,
                recording = true,
                supported = setOf(1001, 2017),
                failed = true,
            ),
        )
        assertFalse(
            PhotoCapture.shouldFallbackTo2017(
                attemptedCmd = 1001,
                recording = false,
                supported = setOf(1001, 2017),
                failed = true,
            ),
        )
        assertFalse(
            PhotoCapture.shouldFallbackTo2017(
                attemptedCmd = 1001,
                recording = true,
                supported = setOf(1001),
                failed = true,
            ),
        )
        assertTrue(
            PhotoCapture.shouldFallbackTo2017(
                attemptedCmd = 1001,
                recording = true,
                supported = null,
                failed = true,
            ),
        )
    }
}
