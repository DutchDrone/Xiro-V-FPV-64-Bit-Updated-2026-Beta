package nl.xiro.xplorerv.gps

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

data class LastKnownFix(
    val latitude: Double,
    val longitude: Double,
    val homeLatitude: Double?,
    val homeLongitude: Double?,
    val savedAtMs: Long,
)

/**
 * Last-known GPS lives only in an AES-256-GCM blob. Key is generated in AndroidKeyStore.
 * Decrypt only in RAM when the user explicitly reveals the position.
 */
class EncryptedGpsStore(
    private val file: File,
    private val crypto: GpsCrypto,
    private val onKeyInvalidated: () -> Unit = {},
) {
    @Volatile
    private var ramFix: LastKnownFix? = null

    fun hasStoredFix(): Boolean = file.isFile && file.length() > AesGcmGpsCrypto.IV_BYTES.toLong()

    fun storedStateLabel(dutch: Boolean): String {
        return if (hasStoredFix()) {
            if (dutch) "Opgeslagen: 1 positie (AES-256)" else "Stored: 1 position (AES-256)"
        } else {
            if (dutch) "Leeg" else "Empty"
        }
    }

    fun save(fix: LastKnownFix) {
        runCatching {
            val plain = encode(fix)
            val blob = crypto.encrypt(plain)
            file.parentFile?.mkdirs()
            file.writeBytes(blob)
            plain.fill(0)
        }.onFailure {
            if (isKeyFailure(it)) {
                erase()
                onKeyInvalidated()
            }
        }
    }

    fun reveal(): LastKnownFix? {
        ramFix?.let { return it }
        if (!hasStoredFix()) return null
        return runCatching {
            val blob = file.readBytes()
            val plain = crypto.decrypt(blob)
            val decoded = decode(plain)
            plain.fill(0)
            ramFix = decoded
            decoded
        }.getOrElse {
            if (isKeyFailure(it)) {
                erase()
                onKeyInvalidated()
            }
            null
        }
    }

    fun hide() {
        ramFix = null
    }

    fun erase() {
        ramFix = null
        runCatching {
            if (file.exists()) {
                file.writeBytes(ByteArray(0))
                file.delete()
            }
        }
    }

    fun diskBytes(): ByteArray = if (file.isFile) file.readBytes() else ByteArray(0)

    private fun isKeyFailure(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            if (current is KeyPermanentlyInvalidatedException) return true
            if (current is java.security.InvalidKeyException) return true
            if (current.javaClass.name.contains("KeyStore")) return true
            current = current.cause
        }
        return false
    }

    companion object {
        const val FILE_NAME = "encrypted_gps.bin"
        const val KEY_ALIAS = "xiro_v_gps_aes256"

        fun create(context: Context): EncryptedGpsStore {
            val file = File(context.filesDir, FILE_NAME)
            return EncryptedGpsStore(
                file = file,
                crypto = AndroidKeystoreGpsCrypto(),
                onKeyInvalidated = { file.delete() },
            )
        }

        fun encode(fix: LastKnownFix): ByteArray {
            val buf = ByteBuffer.allocate(8 * 5 + 8)
            buf.putDouble(fix.latitude)
            buf.putDouble(fix.longitude)
            buf.putDouble(fix.homeLatitude ?: Double.NaN)
            buf.putDouble(fix.homeLongitude ?: Double.NaN)
            buf.putLong(fix.savedAtMs)
            return buf.array()
        }

        fun decode(plain: ByteArray): LastKnownFix {
            val buf = ByteBuffer.wrap(plain)
            val lat = buf.double
            val lon = buf.double
            val homeLat = buf.double
            val homeLon = buf.double
            val at = buf.long
            return LastKnownFix(
                latitude = lat,
                longitude = lon,
                homeLatitude = homeLat.takeIf { it.isFinite() },
                homeLongitude = homeLon.takeIf { it.isFinite() },
                savedAtMs = at,
            )
        }
    }
}

class AndroidKeystoreGpsCrypto : GpsCrypto {
    private val inner = AesGcmGpsCrypto(keyProvider = { getOrCreateKey() })

    override fun encrypt(plain: ByteArray): ByteArray = try {
        inner.encrypt(plain)
    } catch (t: Throwable) {
        throw t
    }

    override fun decrypt(blob: ByteArray): ByteArray = try {
        inner.decrypt(blob)
    } catch (t: Throwable) {
        throw t
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = store.getKey(EncryptedGpsStore.KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                EncryptedGpsStore.KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    }
}
