package nl.xiro.xplorerv.gps

import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.telemetry.DamSquareFrames
import nl.xiro.xplorerv.telemetry.DecodeResult
import nl.xiro.xplorerv.telemetry.Udp6800LiveSnapshot
import nl.xiro.xplorerv.telemetry.XiroTelemetryDecoder
import nl.xiro.xplorerv.ui.fpv.FpvUiState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit
import javax.crypto.KeyGenerator
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class GpsStoragePrivacyRegressionTest {
    private lateinit var app: XiroApp

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        useSoftwareCrypto(app.gpsStore)
        app.gpsStore.erase()
    }

    @Test
    fun queuedSaveBeforeEraseDoesNotRestoreCoordinates() {
        val settings = AppSettings.defaults()
        assertTrue(settings.gpsMasked)
        assertTrue(settings.gpsRedacted)

        val executor = gpsSaveExecutor()
        val release = CountDownLatch(1)
        val blocked = CountDownLatch(1)
        executor.execute {
            blocked.countDown()
            check(release.await(5, TimeUnit.SECONDS))
        }
        check(blocked.await(5, TimeUnit.SECONDS))

        tickDamFix()
        app.gpsStore.erase()
        release.countDown()
        drain(executor)

        assertFalse(app.gpsStore.hasStoredFix())
        assertTrue(app.gpsStore.reveal() == null)
    }

    @Test
    fun identicalPositionIsNotWrittenAgain() {
        val dir = createTempDirectory(prefix = "gps-identical").toFile()
        val file = File(dir, EncryptedGpsStore.FILE_NAME)
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val store = EncryptedGpsStore(file, AesGcmGpsCrypto({ key }))
        val fix = LastKnownFix(
            DamSquareFrames.LAT.toDouble(),
            DamSquareFrames.LON.toDouble(),
            DamSquareFrames.HOME_LAT.toDouble(),
            DamSquareFrames.HOME_LON.toDouble(),
            1_700_000_000_000L,
        )
        store.save(fix)
        val first = store.diskBytes()
        store.save(fix.copy(savedAtMs = fix.savedAtMs + 1_000L))
        assertArrayEquals(first, store.diskBytes())
        dir.deleteRecursively()
    }

    @Test
    fun backupRulesExcludeGpsTempFile() {
        val backup = readFirst("src/main/res/xml/backup_rules.xml", "app/src/main/res/xml/backup_rules.xml")
        val extraction = readFirst("src/main/res/xml/data_extraction_rules.xml", "app/src/main/res/xml/data_extraction_rules.xml")
        listOf(backup, extraction).forEach { xml ->
            assertTrue(xml.contains("encrypted_gps.bin.tmp"))
        }
    }

    private fun tickDamFix() {
        val decoded = XiroTelemetryDecoder.decode(DamSquareFrames.valid())
        val frame = (decoded as DecodeResult.Ok).frame
        app.flightSafety.onTick(
            settings = AppSettings.defaults(),
            state = FpvUiState(
                udp6800 = Udp6800LiveSnapshot(
                    listening = true,
                    stale = false,
                    lastFrame = frame,
                ),
            ),
            playerState = "Live",
            playerError = null,
            wasLive = true,
            reconnectAttempt = 0,
            rssiDbm = -50,
            adaptiveSteppedDown = false,
            nowMs = 5_000L,
        )
    }

    private fun gpsSaveExecutor(): ExecutorService {
        val field = app.flightSafety.javaClass.getDeclaredField("gpsSaveExecutor")
        field.isAccessible = true
        return field.get(app.flightSafety) as ExecutorService
    }

    private fun drain(executor: ExecutorService) {
        val done = CountDownLatch(1)
        executor.execute { done.countDown() }
        check(done.await(5, TimeUnit.SECONDS))
    }

    private fun useSoftwareCrypto(store: EncryptedGpsStore) {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val field = EncryptedGpsStore::class.java.getDeclaredField("crypto")
        field.isAccessible = true
        field.set(store, AesGcmGpsCrypto({ key }))
    }

    private fun readFirst(vararg paths: String): String {
        val file = paths.map(::File).firstOrNull { it.isFile } ?: error("missing backup rules")
        return file.readText()
    }
}
