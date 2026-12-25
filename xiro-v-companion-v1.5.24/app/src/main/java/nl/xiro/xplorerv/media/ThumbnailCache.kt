package nl.xiro.xplorerv.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache

data class ThumbnailResult(
    val bitmap: Bitmap? = null,
    val error: String? = null,
)

object ThumbnailCache {
    private val cache = LruCache<String, ThumbnailResult>(48)

    fun get(url: String): ThumbnailResult? = cache.get(url)

    fun put(url: String, result: ThumbnailResult) {
        cache.put(url, result)
    }

    fun decodeJpeg(bytes: ByteArray): Bitmap? {
        if (bytes.size < 3) return null
        if (bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte()) return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    fun looksLikeXml(bytes: ByteArray): Boolean {
        val head = bytes.decodeToString(0, minOf(bytes.size, 80))
        return head.contains("<Function>", ignoreCase = true) || head.contains("<?xml", ignoreCase = true)
    }
}
