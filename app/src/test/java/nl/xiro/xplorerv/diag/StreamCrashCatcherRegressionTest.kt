package nl.xiro.xplorerv.diag

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StreamCrashCatcherRegressionTest {
    @Test
    fun launchReadsHistoricalExitReasonsAndShowsCopyShareCloseDialog() {
        val store = readMain("java/nl/xiro/xplorerv/diag/CrashLogStore.kt")
        val app = readMain("java/nl/xiro/xplorerv/XiroApp.kt")
        val activity = readMain("java/nl/xiro/xplorerv/MainActivity.kt")
        val en = readMain("res/values/strings.xml")
        val nl = readMain("res/values-nl/strings.xml")
        val player = readMain("java/nl/xiro/xplorerv/telemetry/StreamAlertPlayer.kt")
        val fpv = readMain("java/nl/xiro/xplorerv/ui/fpv/FpvScreen.kt")
        val holder = readMain("java/nl/xiro/xplorerv/net/RtspSessionHolder.kt")

        assertTrue(store.contains("getHistoricalProcessExitReasons"))
        assertTrue(store.contains("REASON_CRASH"))
        assertTrue(store.contains("REASON_CRASH_NATIVE"))
        assertTrue(store.contains("REASON_ANR"))
        assertTrue(store.contains("REASON_LOW_MEMORY"))
        assertTrue(store.contains("traceInputStream"))
        assertTrue(store.contains("GpsRedactor.sanitizeText"))
        assertTrue(app.contains("captureHistoricalExits") || store.contains("captureHistoricalExits"))
        assertTrue(activity.contains("AlertDialog"))
        assertTrue(activity.contains("ACTION_SEND"))
        assertTrue(en.contains("crash_dialog_copy") || en.contains("Copy"))
        assertTrue(nl.contains("crash_dialog_copy") || nl.contains("Kopiëren"))
        assertTrue(nl.contains("Delen"))
        assertTrue(nl.contains("Sluiten"))
        assertTrue(player.contains("Throwable"))
        assertTrue(player.contains("ToneGenerator"))
        assertFalse(player.contains("val tone = ToneGenerator"))
        assertFalse(
            "per-frame noteRenderedFrame must not copy lastFrameAt into ui",
            holder.substringAfter("fun noteRenderedFrame()").substringBefore("fun noteSdpAsKbps").contains("lastFrameAt = now"),
        )
        assertTrue(fpv.contains("NonCancellable"))
        val xiroApp = readMain("java/nl/xiro/xplorerv/XiroApp.kt")
        assertTrue(xiroApp.contains("captureHistoricalExits") || store.contains("captureHistoricalExits"))
    }

    private fun readMain(relative: String): String {
        val candidates = listOf(
            File("src/main/$relative"),
            File("app/src/main/$relative"),
        )
        return candidates.first { it.isFile }.readText()
    }
}
