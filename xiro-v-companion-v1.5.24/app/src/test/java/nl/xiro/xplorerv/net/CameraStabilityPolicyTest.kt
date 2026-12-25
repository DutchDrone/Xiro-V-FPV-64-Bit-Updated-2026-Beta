package nl.xiro.xplorerv.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CameraStabilityPolicyTest {
    @Test
    fun pollIntervalsAndGuardsMatchFragileCameraWifi() {
        assertEquals(15_000L, CameraPollPolicy.HEARTBEAT_MS)
        assertEquals(10_000L, CameraPollPolicy.HUD_POLL_MS)
        assertEquals(3_000L, CameraPollPolicy.QUIET_AFTER_WRITE_MS)
        assertEquals(2_000L, CameraPollPolicy.RECORDING_TIME_GRACE_MS)
        assertEquals(15_000L, CameraPollPolicy.ADAPTIVE_COOLDOWN_AFTER_RECORD_MS)
        assertEquals(4_000L, LowLatencyPlayback.RTSP_TIMEOUT_MS)
        assertEquals(1000, BufferPreset.BALANCED.minBufferMs)
        assertEquals(2500, BufferPreset.BALANCED.maxBufferMs)
        assertEquals(250, BufferPreset.BALANCED.playbackBufferMs)
        assertEquals(500, BufferPreset.BALANCED.rebufferMs)
    }

    @Test
    fun recordingBlocksWritesAndAllowsReads() {
        listOf(2010, 2014, 2002, 2013, 3001, 1001, 3010, 3011).forEach { cmd ->
            assertTrue(CameraCommandGuard.blocked(cmd, recording = true, transitioning = false))
            assertTrue(CameraCommandGuard.blocked(cmd, recording = false, transitioning = true))
        }
        assertFalse(CameraCommandGuard.blocked(3014, recording = true, transitioning = false))
        assertFalse(CameraCommandGuard.blocked(2016, recording = true, transitioning = false))
        assertTrue(CameraCommandGuard.blocked(2001, recording = true, transitioning = true))
    }

    @Test
    fun rtspStaysUpOnTabSwitchAndPausesHitBoxOffFly() {
        assertFalse(RtspRetainPolicy.shouldRelease(RtspRetainPolicy.ReleaseReason.TAB_SWITCH))
        assertTrue(RtspRetainPolicy.shouldRelease(RtspRetainPolicy.ReleaseReason.ACTIVITY_STOP))
        assertTrue(RtspRetainPolicy.shouldRelease(RtspRetainPolicy.ReleaseReason.RECORD_TRANSITION))
        assertTrue(RtspRetainPolicy.shouldRelease(RtspRetainPolicy.ReleaseReason.SD_DOWNLOAD))
        assertTrue(RtspRetainPolicy.shouldPauseHitBox(onFlyTab = false, activityStarted = true))
        assertFalse(RtspRetainPolicy.shouldPauseHitBox(onFlyTab = true, activityStarted = true))
        assertFalse(
            RtspRetainPolicy.shouldRunRtsp(
                activityStarted = true,
                downloadActive = true,
                recordTransitioning = false,
                flySessionWanted = true,
            ),
        )
    }

    @Test
    fun formatSdNeverUsesParZeroInAppSources() {
        val roots = listOf(
            File("src/main/java"),
            File("app/src/main/java"),
        )
        val root = roots.first { it.exists() }
        val hits = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { index, line ->
                    if (line.contains("3010") && line.contains("par=0")) "${file.path}:${index + 1}:$line" else null
                }
            }
            .toList()
        assertTrue(hits.joinToString(), hits.isEmpty())
        assertEquals("http://192.168.1.254/?custom=1&cmd=3010&par=1", NovatekUrlBuilder.buildFormatSdUrl("192.168.1.254"))
    }

    @Test
    fun cameraDispatcherIsSingleFlight() {
        val manager = DroneNetworkManager(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val client = DroneHttpClient(manager, CameraHttpGate())
        assertEquals(1, client.cameraMaxRequestsPerHost)
        assertEquals(2, client.cameraMaxRequests)
    }
}
