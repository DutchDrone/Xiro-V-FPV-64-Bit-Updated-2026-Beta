package nl.xiro.xplorerv.vision

import com.google.common.flogger.FluentLogger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FloggerKeepRobolectricTest {
    @Test
    fun fluentLoggerCallerFinderContractHolds() {
        val loggerClass = Class.forName("com.google.common.flogger.FluentLogger")
        assertEquals("com.google.common.flogger.FluentLogger", loggerClass.name)
        assertNotNull(Class.forName("com.google.common.flogger.util.CallerFinder"))
        assertNotNull(Class.forName("com.google.common.flogger.backend.system.StackBasedCallerFinder"))
        assertNotNull(Class.forName("com.google.common.flogger.backend.system.DefaultPlatform"))
        assertNotNull(Class.forName("com.google.mediapipe.framework.Graph", false, javaClass.classLoader))
        val logger = FluentLogger.forEnclosingClass()
        assertNotNull(logger)
        assertEquals("com.google.common.flogger.FluentLogger", logger.javaClass.name)
    }

    @Test
    fun releaseKeepRulesPreserveFloggerAndMediaPipe() {
        val rules = listOf(
            File("proguard-rules.pro"),
            File("app/proguard-rules.pro"),
        ).firstOrNull { it.isFile }?.readText().orEmpty()
        assertTrue("proguard-rules.pro missing", rules.isNotBlank())
        assertTrue(rules.contains("-keep class com.google.common.flogger.** { *; }"))
        assertTrue(rules.contains("-keep class com.google.mediapipe.** { *; }"))
        assertTrue(rules.contains("com.google.common.flogger.backend.system.StackBasedCallerFinder"))
        assertTrue(rules.contains("com.google.common.flogger.util.CallerFinder"))
        assertFalse(rules.contains("-keep,allowobfuscation class com.google.common.flogger"))
    }
}
