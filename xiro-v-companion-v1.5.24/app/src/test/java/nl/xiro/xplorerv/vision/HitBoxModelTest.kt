package nl.xiro.xplorerv.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class HitBoxModelTest {
    @Test
    fun modelsExposeConcreteLite0AndLite2Values() {
        assertEquals("efficientdet_lite0_int8.tflite", HitBoxModel.LITE0.assetName)
        assertEquals("efficientdet_lite2_int8.tflite", HitBoxModel.LITE2.assetName)
        assertEquals("Snel (Lite0)", HitBoxModel.LITE0.chipName(dutch = true))
        assertEquals("Fast (Lite0)", HitBoxModel.LITE0.chipName(dutch = false))
        assertEquals("Scherp (Lite2)", HitBoxModel.LITE2.chipName(dutch = true))
        assertEquals("Sharp (Lite2)", HitBoxModel.LITE2.chipName(dutch = false))
        assertTrue(HitBoxModel.LITE0.detail(dutch = true).contains("4.4 MB"))
        assertTrue(HitBoxModel.LITE2.detail(dutch = true).contains("7.5 MB"))
        assertEquals(HitBoxModel.LITE0, HitBoxModel.fromStorage("nope"))
        assertEquals(HitBoxModel.LITE2, HitBoxModel.fromStorage("lite2"))
    }

    @Test
    fun hotSwapResetsTrackerAndLoadsTheRightAsset() {
        val first = HitBoxHotSwap.plan(null, HitBoxModel.LITE0)
        assertFalse(first.closeOld)
        assertTrue(first.resetTracker)
        assertEquals("efficientdet_lite0_int8.tflite", first.assetName)

        val swap = HitBoxHotSwap.plan(HitBoxModel.LITE0.assetName, HitBoxModel.LITE2)
        assertTrue(swap.closeOld)
        assertTrue(swap.resetTracker)
        assertEquals("efficientdet_lite2_int8.tflite", swap.assetName)

        val same = HitBoxHotSwap.plan(HitBoxModel.LITE2.assetName, HitBoxModel.LITE2)
        assertFalse(same.closeOld)
        assertFalse(same.resetTracker)
    }

    @Test
    fun bundledLite2AssetMatchesOfficialSizeAndSha256() {
        val file = listOf(
            File("src/main/assets/efficientdet_lite2_int8.tflite"),
            File("app/src/main/assets/efficientdet_lite2_int8.tflite"),
        ).first { it.exists() }
        assertEquals(7_515_971L, file.length())
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        assertEquals("b3f50554cb0ea559e90328845f7d9ba4d13c8bff372914d24e06bc8bb72fa896", hex)
        val lite0 = listOf(
            File("src/main/assets/efficientdet_lite0_int8.tflite"),
            File("app/src/main/assets/efficientdet_lite0_int8.tflite"),
        ).first { it.exists() }
        assertEquals(4_602_795L, lite0.length())
    }
}
