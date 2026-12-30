package nl.xiro.xplorerv.v1530

import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.net.LiveEdgeCatchUp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Source replay of the owner log values that triggered v1.5.29 catch-up.
 * Uses only APIs present on v1.5.29 so the same assertions can run on that tree.
 */
class V1529CatchUpSeekReplayTest {
    @Test
    fun ownerLogCatchUpPathMustNotSeekOrChangePlaybackSpeed() {
        val bufferedMs = 1_033L
        val gapMs = 405L
        val thresholdMs = AppSettings.defaults().liveEdgeCatchUpMs.toLong()
        assertTrue(LiveEdgeCatchUp.shouldCatchUp(bufferedMs, gapMs, live = true, thresholdMs = thresholdMs))

        val holder = readMain("java/nl/xiro/xplorerv/net/RtspSessionHolder.kt")
        val catchUp = extractFunction(holder, "maybeCatchUpLiveEdge")
        val seekInCatchUp = catchUp.contains("seekToDefaultPosition") || catchUp.contains("seekTo(")
        assertFalse(
            "owner-log catch-up must not seek; v1.5.29 maybeCatchUpLiveEdge calls seekToDefaultPosition",
            seekInCatchUp,
        )
        assertFalse(holder.contains("seekToDefaultPosition"))
        assertFalse(holder.contains("playbackParameters"))
        assertFalse(holder.contains("setPlaybackParameters"))
    }

    private fun extractFunction(source: String, name: String): String {
        val start = source.indexOf("fun $name")
        if (start < 0) return ""
        val brace = source.indexOf('{', start)
        if (brace < 0) return source.substring(start)
        var depth = 0
        for (i in brace until source.length) {
            when (source[i]) {
                '{' -> depth += 1
                '}' -> {
                    depth -= 1
                    if (depth == 0) return source.substring(start, i + 1)
                }
            }
        }
        return source.substring(start)
    }

    private fun readMain(relative: String): String {
        val file = File("src/main/$relative").takeIf { it.exists() } ?: File("app/src/main/$relative")
        return file.readText()
    }
}
