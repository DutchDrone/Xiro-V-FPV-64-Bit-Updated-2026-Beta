package nl.xiro.xplorerv.net

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordTransitionSequencerTest {
    @Test
    fun startRecordFollowsNovatekOrder() = runBlocking {
        val ports = FakePorts()
        val outcome = RecordTransitionSequencer(ports).start()
        assertTrue(outcome.started)
        assertTrue(outcome.recording)
        assertEquals(
            listOf("WAIT_INFLIGHT", "PAUSE_POLLS", "RTSP_STOP", "CMD_2009", "CMD_2001", "SETTLE", "RTSP_START", "RESUME_POLLS"),
            outcome.steps.filter { it != "ERROR" },
        )
        assertEquals(1, outcome.rtspRestarts)
        assertEquals(listOf("2009", "2001:1"), ports.httpCalls)
    }

    @Test
    fun stopRecordFollowsNovatekOrderWithout2009() = runBlocking {
        val ports = FakePorts()
        val outcome = RecordTransitionSequencer(ports).stop()
        assertFalse(outcome.recording)
        assertEquals(
            listOf("WAIT_INFLIGHT", "PAUSE_POLLS", "RTSP_STOP", "CMD_2001", "SETTLE", "RTSP_START", "RESUME_POLLS"),
            outcome.steps.filter { it != "ERROR" },
        )
        assertEquals(listOf("2001:0"), ports.httpCalls)
        assertEquals(1, outcome.rtspRestarts)
    }

    @Test
    fun cmd2009ValueZeroAbortsAndRestartsRtsp() = runBlocking {
        val ports = FakePorts(value2009 = "0")
        val outcome = RecordTransitionSequencer(ports).start()
        assertTrue(outcome.abortedSdNotReady)
        assertFalse(outcome.recording)
        assertFalse(ports.httpCalls.any { it.startsWith("2001") })
        assertEquals(1, outcome.rtspRestarts)
        assertTrue(outcome.steps.contains("RTSP_START"))
        assertTrue(outcome.steps.contains("RESUME_POLLS"))
    }

    @Test
    fun cmd2009TimeoutContinuesTo2001() = runBlocking {
        val ports = FakePorts(timeout2009 = true)
        val outcome = RecordTransitionSequencer(ports).start()
        assertTrue(outcome.started)
        assertTrue(ports.httpCalls.contains("2001:1"))
    }

    @Test
    fun cmd2001ErrorsKeepRecordingHonestAndRestartRtsp() = runBlocking {
        listOf(-7, -8, -13).forEach { status ->
            val ports = FakePorts(status2001 = status)
            val outcome = RecordTransitionSequencer(ports).start()
            assertFalse(outcome.recording)
            assertTrue(outcome.error!!.contains("Status=$status") || outcome.error!!.contains("$status"))
            assertEquals(1, outcome.rtspRestarts)
            assertTrue(outcome.steps.contains("RESUME_POLLS"))
        }
        val timeoutPorts = FakePorts(timeout2001 = true)
        val timeoutOutcome = RecordTransitionSequencer(timeoutPorts).start()
        assertFalse(timeoutOutcome.recording)
        assertEquals(1, timeoutOutcome.rtspRestarts)
        assertTrue(timeoutOutcome.steps.contains("RESUME_POLLS"))
        val stopFail = RecordTransitionSequencer(FakePorts(status2001 = -13)).stop()
        assertTrue(stopFail.recording)
        assertEquals(1, stopFail.rtspRestarts)
    }

    private class FakePorts(
        private val value2009: String = "1200",
        private val timeout2009: Boolean = false,
        private val status2001: Int = 0,
        private val timeout2001: Boolean = false,
    ) : RecordTransitionSequencer.Ports {
        val httpCalls = mutableListOf<String>()
        override suspend fun waitInflight(timeoutMs: Long) = true
        override fun pausePolls() {}
        override fun resumePolls() {}
        override suspend fun stopRtsp() {}
        override suspend fun startRtspOnce() {}
        override suspend fun waitRtspLive(timeoutMs: Long) {}
        override suspend fun httpGet(cmd: Int, par: String?, timeoutMs: Int, str: String?): HttpProbeResult {
            if (cmd == 2009) {
                httpCalls += "2009"
                if (timeout2009) return fail(cmd)
                return ok(cmd, status = 0, value = value2009)
            }
            if (cmd == 2001) {
                httpCalls += "2001:$par"
                if (timeout2001) return fail(cmd)
                return ok(cmd, status = status2001, value = null)
            }
            httpCalls += "$cmd"
            return ok(cmd, 0, null)
        }
        override fun log(step: String, detail: String) {}
        override suspend fun delayMs(ms: Long) {}
        override fun nowMs(): Long = 0L

        private fun ok(cmd: Int, status: Int, value: String?) = HttpProbeResult(
            url = "cmd=$cmd",
            success = true,
            code = 200,
            body = buildString {
                append("<Function><Cmd>$cmd</Cmd><Status>$status</Status>")
                if (value != null) append("<Value>$value</Value>")
                append("</Function>")
            },
            contentType = "text/xml",
            latencyMs = 10,
            error = null,
        )

        private fun fail(cmd: Int) = HttpProbeResult(
            url = "cmd=$cmd",
            success = false,
            code = null,
            body = null,
            contentType = null,
            latencyMs = 2000,
            error = "SocketTimeoutException: timeout",
        )
    }
}
