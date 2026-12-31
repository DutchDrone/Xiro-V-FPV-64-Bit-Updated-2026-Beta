package nl.xiro.xplorerv.diag

import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class CrashLogStoreRobolectricTest {
    @Test
    fun timestampUsesIsoOffsetAndLatestCrashOverwrites() {
        val previous = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Amsterdam"))
        try {
            val stamp = CrashLogStore.formatTimestamp(Date(1_735_132_208_835L))
            assertTrue(stamp.contains("T"))
            assertTrue(stamp.contains("+") || stamp.contains("-"))
            assertFalse(stamp.matches(Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3}""")))
            val app = ApplicationProvider.getApplicationContext<XiroApp>()
            CrashLogStore.clear(app)
            CrashLogStore.write(app, Thread.currentThread(), IllegalStateException("first"))
            CrashLogStore.write(app, Thread.currentThread(), IllegalStateException("second"))
            val stored = CrashLogStore.read(app).orEmpty()
            assertTrue(stored.contains("time="))
            assertTrue(stored.contains("second"))
            assertFalse(stored.contains("first"))
            val timeLine = stored.lineSequence().first { it.startsWith("time=") }
            assertTrue(timeLine.contains("T"))
            assertTrue(timeLine.contains("+") || timeLine.contains("-"))
        } finally {
            TimeZone.setDefault(previous)
            val app = ApplicationProvider.getApplicationContext<XiroApp>()
            CrashLogStore.clear(app)
        }
    }
}
