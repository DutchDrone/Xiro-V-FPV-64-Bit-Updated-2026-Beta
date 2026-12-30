package nl.xiro.xplorerv.gps

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import nl.xiro.xplorerv.diag.DiagnosticLog
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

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

    @Volatile
    private var lastSavedFix: LastKnownFix? = null

    @Volatile
    var lastError: String? = null
        private set

    private val lock = Any()
    private val generation = AtomicLong(0)

    fun hasStoredFix(): Boolean = synchronized(lock) {
        file.isFile && file.length() > AesGcmGpsCrypto.IV_BYTES.toLong()
    }

    fun storedStateLabel(dutch: Boolean): String {
        val error = lastError
        if (!error.isNullOrBlank()) {
            return if (dutch) "GPS-opslagfout: $error" else "GPS storage error: $error"
        }
        return if (hasStoredFix()) {
            if (dutch) "Opgeslagen: 1 positie (AES-256)" else "Stored: 1 position (AES-256)"
        } else {
            if (dutch) "Leeg" else "Empty"
        }
    }

    fun currentGeneration(): Long = generation.get()

    fun save(fix: LastKnownFix, expectedGeneration: Long = generation.get()) {
        if (generation.get() != expectedGeneration) return
        try {
            val plain = encode(fix)
            val blob = crypto.encrypt(plain)
            plain.fill(0)
            synchronized(lock) {
                if (generation.get() != expectedGeneration) {
                    return
                }
                if (samePosition(lastSavedFix, fix) && hasStoredFixLocked()) {
                    return
                }
                atomicWrite(blob)
                lastSavedFix = fix
                lastError = null
            }
        } catch (t: Throwable) {
            surface("save", t)
            if (isKeyFailure(t)) {
                clear()
                onKeyInvalidated()
            }
        }
    }

    fun reveal(): LastKnownFix? {
        synchronized(lock) {
            ramFix?.let { return it }
            if (!(file.isFile && file.length() > AesGcmGpsCrypto.IV_BYTES.toLong())) return null
            return try {
                val blob = file.readBytes()
                val plain = crypto.decrypt(blob)
                val decoded = decode(plain)
                plain.fill(0)
                ramFix = decoded
                lastError = null
                decoded
            } catch (t: Throwable) {
                surface("reveal", t)
                if (isKeyFailure(t)) {
                    clearLocked()
                    onKeyInvalidated()
                }
                null
            }
        }
    }

    fun hide() {
        synchronized(lock) {
            ramFix = null
        }
    }

    fun erase(): Boolean = clear()

    fun clear(): Boolean {
        synchronized(lock) {
            clearLocked()
            return lastError == null && !file.exists() && ramFix == null
        }
    }

    fun diskBytes(): ByteArray = synchronized(lock) {
        if (file.isFile) file.readBytes() else ByteArray(0)
    }

    private fun clearLocked() {
        generation.incrementAndGet()
        ramFix = null
        lastSavedFix = null
        try {
            val tmp = tmpFile()
            if (tmp.exists()) tmp.delete()
            if (file.exists()) {
                file.writeBytes(ByteArray(0))
                file.delete()
            }
            lastError = null
        } catch (t: Throwable) {
            surface("clear", t)
        }
    }

    private fun atomicWrite(blob: ByteArray) {
        file.parentFile?.mkdirs()
        val tmp = tmpFile()
        FileOutputStream(tmp).use { out ->
            out.write(blob)
            out.flush()
            out.fd.sync()
        }
        try {
            Files.move(
                tmp.toPath(),
                file.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            FileOutputStream(file).use { out ->
                tmp.inputStream().use { input -> input.copyTo(out) }
                out.flush()
                out.fd.sync()
            }
            if (!file.isFile || file.length() != blob.size.toLong()) {
                throw java.io.IOException("GPS atomic fallback wrote ${file.length()} of ${blob.size} bytes")
            }
        } catch (moveError: Exception) {
            FileOutputStream(file).use { out ->
                tmp.inputStream().use { input -> input.copyTo(out) }
                out.flush()
                out.fd.sync()
            }
            if (!file.isFile || file.length() != blob.size.toLong()) {
                throw moveError
            }
        }
        if (tmp.exists()) tmp.delete()
    }

    private fun hasStoredFixLocked(): Boolean =
        file.isFile && file.length() > AesGcmGpsCrypto.IV_BYTES.toLong()

    private fun samePosition(previous: LastKnownFix?, next: LastKnownFix): Boolean {
        if (previous == null) return false
        return previous.latitude == next.latitude &&
            previous.longitude == next.longitude &&
            previous.homeLatitude == next.homeLatitude &&
            previous.homeLongitude == next.homeLongitude
    }

    private fun tmpFile(): File = File(file.parentFile ?: file.absoluteFile.parentFile, file.name + ".tmp")

    private fun surface(op: String, error: Throwable) {
        val message = error.javaClass.simpleName + ": " + (error.message ?: op)
        lastError = message
        DiagnosticLog.record("FOUT", "GPS $op", message)
    }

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
                onKeyInvalidated = { },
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
    override fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AesGcmGpsCrypto.TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv ?: error("Android Keystore did not generate a GCM IV")
        val encrypted = cipher.doFinal(plain)
        return GpsBlobFormat.pack(iv, encrypted)
    }

    override fun decrypt(blob: ByteArray): ByteArray {
        var last: Exception? = null
        for ((iv, body) in GpsBlobFormat.unpackCandidates(blob)) {
            try {
                val cipher = Cipher.getInstance(AesGcmGpsCrypto.TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(AesGcmGpsCrypto.TAG_BITS, iv))
                return cipher.doFinal(body)
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IllegalArgumentException("ciphertext too short")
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
