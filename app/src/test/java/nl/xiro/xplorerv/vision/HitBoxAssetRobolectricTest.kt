package nl.xiro.xplorerv.vision

import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class HitBoxAssetRobolectricTest {
    @Test
    fun packagedLite0AndLite2AssetsMatchOfficialHashes() {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        assertAsset(app, "efficientdet_lite0_int8.tflite", 4_602_795, "0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb")
        assertAsset(app, "efficientdet_lite2_int8.tflite", 7_515_971, "b3f50554cb0ea559e90328845f7d9ba4d13c8bff372914d24e06bc8bb72fa896")
    }

    private fun assertAsset(app: XiroApp, name: String, size: Int, sha256: String) {
        val bytes = app.assets.open(name).use { it.readBytes() }
        assertEquals(size, bytes.size)
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val hex = digest.joinToString("") { "%02x".format(it) }
        assertEquals(sha256, hex)
    }
}
