package nl.xiro.xplorerv.gps

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.crypto.KeyGenerator

class EncryptedGpsStoreTest {
    @Test
    fun roundTripUsesRandomIvTamperFailsAndEraseWipes() {
        val dir = createTempDir(prefix = "gps-store")
        val file = File(dir, EncryptedGpsStore.FILE_NAME)
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val store = EncryptedGpsStore(file, AesGcmGpsCrypto({ key }))
        val fix = LastKnownFix(52.37310, 4.89250, 52.37310, 4.89250, 1_700_000_000_000L)
        store.save(fix)
        val first = store.diskBytes()
        assertTrue(first.size > 1 + AesGcmGpsCrypto.IV_BYTES)
        assertEquals(1, first[0].toInt())
        val plain = EncryptedGpsStore.encode(fix)
        assertFalse(first.contentEquals(plain))
        assertFalse(String(first, Charsets.ISO_8859_1).contains("52.37310"))
        store.save(fix)
        val second = store.diskBytes()
        assertFalse(first.copyOfRange(1, 13).contentEquals(second.copyOfRange(1, 13)))
        val revealed = store.reveal()
        assertEquals(52.37310, revealed!!.latitude, 0.000001)
        store.hide()
        val tampered = second.copyOf()
        tampered[tampered.lastIndex] = (tampered.last().toInt() xor 0x01).toByte()
        file.writeBytes(tampered)
        assertNull(store.reveal())
        store.save(fix)
        store.erase()
        assertFalse(store.hasStoredFix())
        assertFalse(file.exists())
        assertNull(store.reveal())
        assertArrayEquals(ByteArray(0), store.diskBytes())
        dir.deleteRecursively()
    }
}
