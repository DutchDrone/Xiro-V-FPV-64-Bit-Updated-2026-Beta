package nl.xiro.xplorerv.vision

import nl.xiro.xplorerv.telemetry.LinkEventLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HitBoxRuntimeTest {
    @Before
    fun reset() {
        LinkEventLog.resetForTests()
        HitBoxRuntimeStore.reset()
    }

    @Test
    fun initFailureBecomesErrorStateAndDiagLogNeverSilentWait() {
        val error = UnsatisfiedLinkError("libmediapipe_tasks_vision_jni.so")
        HitBoxRuntime.logError("init", error)
        HitBoxRuntimeStore.publish(
            kind = HitBoxRuntimeKind.ERROR,
            reason = HitBoxRuntime.errorReason(error),
        )
        val snapshot = HitBoxRuntimeStore.snapshot.value
        assertEquals(HitBoxRuntimeKind.ERROR, snapshot.kind)
        assertEquals("HitBox · Fout", snapshot.chipLabel)
        assertTrue(snapshot.previewLine.contains("HitBox · Fout"))
        assertTrue(snapshot.reason!!.contains("UnsatisfiedLinkError"))
        val log = LinkEventLog.render()
        assertTrue(log.contains("UnsatisfiedLinkError"))
        assertTrue(log.contains("HitBox init"))
        assertTrue(HitBoxRuntime.chipLabel(HitBoxRuntimeKind.WAITING_VIDEO) == "HitBox · Wacht")
        assertTrue(HitBoxRuntime.chipLabel(HitBoxRuntimeKind.ACTIVE_NO_FRAMES) == "Geen beeldframe")
        assertTrue(HitBoxRuntime.chipLabel(HitBoxRuntimeKind.LOADING_MODEL) == "Model laden…")
    }
}
