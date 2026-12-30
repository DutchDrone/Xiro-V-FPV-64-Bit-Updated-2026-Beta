package nl.xiro.xplorerv.gps

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface GpsCrypto {
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(blob: ByteArray): ByteArray
}

object GpsBlobFormat {
    const val VERSION: Byte = 1
    const val IV_BYTES = 12
    const val TAG_BITS = 128

    fun pack(iv: ByteArray, ciphertextAndTag: ByteArray): ByteArray {
        require(iv.size == IV_BYTES) { "IV must be $IV_BYTES bytes" }
        return byteArrayOf(VERSION) + iv + ciphertextAndTag
    }

    fun unpack(blob: ByteArray): Pair<ByteArray, ByteArray> {
        val candidates = unpackCandidates(blob)
        if (candidates.isEmpty()) error("ciphertext too short")
        return candidates.first()
    }

    /**
     * Versioned blobs are `[VERSION][IV][ciphertext+tag]`. Legacy blobs are `[IV][ciphertext+tag]`.
     * A random legacy IV can start with VERSION, so callers must try every candidate.
     */
    fun unpackCandidates(blob: ByteArray): List<Pair<ByteArray, ByteArray>> {
        val out = mutableListOf<Pair<ByteArray, ByteArray>>()
        if (blob.size > 1 + IV_BYTES && blob[0] == VERSION) {
            out += blob.copyOfRange(1, 1 + IV_BYTES) to blob.copyOfRange(1 + IV_BYTES, blob.size)
        }
        if (blob.size > IV_BYTES) {
            val legacy = blob.copyOfRange(0, IV_BYTES) to blob.copyOfRange(IV_BYTES, blob.size)
            if (out.none { it.first.contentEquals(legacy.first) && it.second.contentEquals(legacy.second) }) {
                out += legacy
            }
        }
        return out
    }
}

/**
 * JVM / Robolectric AES-GCM. Software keys may accept a caller-supplied IV.
 * Android Keystore keys must not use this encrypt path.
 */
class AesGcmGpsCrypto(
    private val keyProvider: () -> SecretKey,
    private val random: SecureRandom = SecureRandom(),
) : GpsCrypto {
    override fun encrypt(plain: ByteArray): ByteArray {
        val iv = ByteArray(IV_BYTES)
        random.nextBytes(iv)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider(), GCMParameterSpec(TAG_BITS, iv))
        val encrypted = cipher.doFinal(plain)
        return GpsBlobFormat.pack(iv, encrypted)
    }

    override fun decrypt(blob: ByteArray): ByteArray {
        var last: Exception? = null
        for ((iv, body) in GpsBlobFormat.unpackCandidates(blob)) {
            try {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, keyProvider(), GCMParameterSpec(TAG_BITS, iv))
                return cipher.doFinal(body)
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IllegalArgumentException("ciphertext too short")
    }

    companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
