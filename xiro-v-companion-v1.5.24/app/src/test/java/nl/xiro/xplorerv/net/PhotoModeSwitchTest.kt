package nl.xiro.xplorerv.net

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoModeSwitchTest {
    @Test
    fun polarityMapsPhotoAndMoviePars() {
        assertEquals("1", PhotoModeSwitch.moviePar("0"))
        assertEquals("0", PhotoModeSwitch.moviePar("1"))
        assertEquals("0", PhotoModeSwitch.sanitizePhotoPar("x"))
        assertEquals("1", PhotoModeSwitch.sanitizePhotoPar("1"))
        assertTrue(PhotoModeSwitch.needsModeSwitch("-5"))
        assertTrue(PhotoModeSwitch.needsModeSwitch("-13"))
        assertFalse(PhotoModeSwitch.needsModeSwitch("0"))
    }

    @Test
    fun autoSwitchNeverRunsWhileRecordingOrWhenDisabled() {
        assertFalse(
            PhotoModeSwitch.canAutoSwitch(
                autoEnabled = true,
                recording = true,
                transitioning = false,
                supported = setOf(3001),
                status = "-5",
            ),
        )
        assertFalse(
            PhotoModeSwitch.canAutoSwitch(
                autoEnabled = false,
                recording = false,
                transitioning = false,
                supported = setOf(3001),
                status = "-5",
            ),
        )
        assertTrue(
            PhotoModeSwitch.canAutoSwitch(
                autoEnabled = true,
                recording = false,
                transitioning = false,
                supported = setOf(3001),
                status = "-5",
            ),
        )
    }

    @Test
    fun sequencerRetriesAfter3001Par0AndRestoresMovieMode() = runBlocking {
        val ports = FakePhotoPorts(firstStatus = "-5", retryStatus = "0")
        val outcome = PhotoModeSwitchSequencer(ports).capture(
            photoModePar = "0",
            autoEnabled = true,
            recording = false,
            transitioning = false,
            supported = setOf(1001, 1003, 3001),
            timeoutMs = 2_000,
            dutch = false,
        )
        assertTrue(outcome.ok)
        assertTrue(outcome.switched)
        assertEquals(2, outcome.sent1001)
        assertEquals(2, outcome.sent3001)
        assertEquals(listOf("0", "1"), ports.modePars)
        assertTrue(ports.rtspStopped)
        assertTrue(ports.rtspStarted)
        assertFalse(ports.commands.contains(2017))
    }

    @Test
    fun sequencerUsesPolarity1AndDoesNotSwitchWhenDisabled() = runBlocking {
        val switched = FakePhotoPorts(firstStatus = "-5", retryStatus = "0")
        val flipped = PhotoModeSwitchSequencer(switched).capture(
            photoModePar = "1",
            autoEnabled = true,
            recording = false,
            transitioning = false,
            supported = null,
            timeoutMs = 2_000,
            dutch = true,
        )
        assertTrue(flipped.ok)
        assertEquals(listOf("1", "0"), switched.modePars)

        val disabled = FakePhotoPorts(firstStatus = "-5", retryStatus = "0")
        val skipped = PhotoModeSwitchSequencer(disabled).capture(
            photoModePar = "0",
            autoEnabled = false,
            recording = false,
            transitioning = false,
            supported = setOf(3001),
            timeoutMs = 2_000,
            dutch = false,
        )
        assertFalse(skipped.ok)
        assertEquals(0, skipped.sent3001)
        assertTrue(skipped.error!!.contains("WIFIAPP_RET_FILE_ERROR") || skipped.error!!.contains("-5"))
        assertFalse(skipped.error!!.contains("cmd=3010&par=0"))
        assertTrue(skipped.error!!.contains("Do not format with par=0") || skipped.error!!.contains("Formatteer niet met par=0"))
    }

    @Test
    fun defaultDisabledNeverSends3001OrStopsRtsp() = runBlocking {
        val ports = FakePhotoPorts(firstStatus = "-5", retryStatus = "0")
        val outcome = PhotoModeSwitchSequencer(ports).capture(
            photoModePar = "0",
            autoEnabled = nl.xiro.xplorerv.data.AppSettings.defaults().photoAutoModeSwitch,
            recording = false,
            transitioning = false,
            supported = setOf(1001, 3001),
            timeoutMs = 2_000,
            dutch = false,
        )
        assertFalse(nl.xiro.xplorerv.data.AppSettings.defaults().photoAutoModeSwitch)
        assertFalse(outcome.ok)
        assertEquals(0, outcome.sent3001)
        assertEquals(1, outcome.sent1001)
        assertEquals(0, outcome.rtspRestarts)
        assertFalse(ports.rtspStopped)
        assertFalse(ports.rtspStarted)
        assertTrue(ports.modePars.isEmpty())
        assertTrue(outcome.error!!.contains("-5"))
    }

    @Test
    fun recordingBlocks3001() = runBlocking {
        val ports = FakePhotoPorts(firstStatus = "-5", retryStatus = "0")
        val outcome = PhotoModeSwitchSequencer(ports).capture(
            photoModePar = "0",
            autoEnabled = true,
            recording = true,
            transitioning = false,
            supported = setOf(3001),
            timeoutMs = 2_000,
        )
        assertTrue(outcome.blocked)
        assertEquals(0, outcome.sent3001)
        assertEquals(0, outcome.sent1001)
        assertTrue(ports.modePars.isEmpty())
    }

    @Test
    fun novatekNamesAndPhotoHintStayHonest() {
        assertEquals("WIFIAPP_RET_FILE_ERROR", NovatekStatusNames.name(-5))
        assertTrue(NovatekStatusNames.format("-5", dutch = false).contains("WIFIAPP_RET_FILE_ERROR"))
        val hint = NovatekStatusNames.photoHint("-5", dutch = true)!!
        assertTrue(hint.contains("3001"))
        assertTrue(hint.contains("par=0").not() || hint.contains("Formatteer niet met par=0"))
        assertFalse(hint.contains("cmd=3010&par=0"))
    }

    private class FakePhotoPorts(
        private val firstStatus: String,
        private val retryStatus: String,
    ) : RecordTransitionSequencer.Ports {
        val commands = mutableListOf<Int>()
        val modePars = mutableListOf<String>()
        var rtspStopped = false
        var rtspStarted = false
        private var photoAttempts = 0

        override suspend fun waitInflight(timeoutMs: Long): Boolean = true
        override fun pausePolls() = Unit
        override fun resumePolls() = Unit
        override suspend fun stopRtsp() {
            rtspStopped = true
        }
        override suspend fun startRtspOnce() {
            rtspStarted = true
        }
        override suspend fun waitRtspLive(timeoutMs: Long) = Unit
        override suspend fun httpGet(cmd: Int, par: String?, timeoutMs: Int, str: String?): HttpProbeResult {
            commands += cmd
            if (cmd == 3001 && par != null) modePars += par
            val status = when (cmd) {
                1001 -> {
                    photoAttempts += 1
                    if (photoAttempts == 1) firstStatus else retryStatus
                }
                else -> "0"
            }
            val value = if (cmd == 1003) "12" else status
            return HttpProbeResult(
                url = "http://192.168.1.254/?custom=1&cmd=$cmd",
                success = true,
                code = 200,
                body = "<Function><Cmd>$cmd</Cmd><Status>$status</Status><Value>$value</Value></Function>",
                contentType = "text/xml",
                latencyMs = 5,
                error = null,
            )
        }
        override fun log(step: String, detail: String) = Unit
        override suspend fun delayMs(ms: Long) = Unit
        override fun nowMs(): Long = 0L
    }
}
