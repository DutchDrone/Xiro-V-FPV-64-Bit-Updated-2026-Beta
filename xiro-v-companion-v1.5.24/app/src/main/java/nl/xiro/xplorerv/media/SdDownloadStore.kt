package nl.xiro.xplorerv.media

import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class SdDownloadSidecar(
    val url: String,
    val remoteFilename: String,
    val expectedSize: Long?,
    val mimeType: String,
    val bytesDownloaded: Long,
    val etag: String? = null,
    val lastModified: String? = null,
)

data class SdPausedDownload(
    val key: String,
    val sidecar: SdDownloadSidecar,
    val partBytes: Long,
)

class SdDownloadStore(private val directory: File) {
    fun keyFor(url: String, filename: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
        val hex = digest.take(8).joinToString("") { "%02x".format(it) }
        val safe = filename.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "file" }
        return "$safe-$hex"
    }

    fun partFile(key: String): File = File(ensureDir(), "$key.part")

    fun sidecarFile(key: String): File = File(ensureDir(), "$key.json")

    fun partSize(key: String): Long = partFile(key).takeIf { it.isFile }?.length() ?: 0L

    fun readSidecar(key: String): SdDownloadSidecar? {
        val file = sidecarFile(key)
        if (!file.isFile) return null
        return runCatching {
            val json = JSONObject(file.readText())
            SdDownloadSidecar(
                url = json.getString("url"),
                remoteFilename = json.getString("remoteFilename"),
                expectedSize = if (json.has("expectedSize") && !json.isNull("expectedSize")) json.getLong("expectedSize") else null,
                mimeType = json.optString("mimeType"),
                bytesDownloaded = json.optLong("bytesDownloaded"),
                etag = json.optString("etag").ifBlank { null },
                lastModified = json.optString("lastModified").ifBlank { null },
            )
        }.getOrNull()
    }

    fun writeSidecar(key: String, sidecar: SdDownloadSidecar) {
        val json = JSONObject()
            .put("url", sidecar.url)
            .put("remoteFilename", sidecar.remoteFilename)
            .put("expectedSize", sidecar.expectedSize ?: JSONObject.NULL)
            .put("mimeType", sidecar.mimeType)
            .put("bytesDownloaded", sidecar.bytesDownloaded)
            .put("etag", sidecar.etag ?: JSONObject.NULL)
            .put("lastModified", sidecar.lastModified ?: JSONObject.NULL)
        sidecarFile(key).writeText(json.toString())
    }

    fun truncatePart(key: String) {
        val part = partFile(key)
        if (part.exists()) {
            part.outputStream().use { }
        } else {
            part.parentFile?.mkdirs()
            part.createNewFile()
        }
        val sidecar = readSidecar(key)
        if (sidecar != null) writeSidecar(key, sidecar.copy(bytesDownloaded = 0L))
    }

    fun delete(key: String) {
        partFile(key).delete()
        sidecarFile(key).delete()
    }

    fun listPaused(): List<SdPausedDownload> {
        val dir = directory.takeIf { it.isDirectory } ?: return emptyList()
        return dir.listFiles { file -> file.name.endsWith(".json") }.orEmpty().mapNotNull { json ->
            val key = json.name.removeSuffix(".json")
            val sidecar = readSidecar(key) ?: return@mapNotNull null
            val bytes = partSize(key)
            if (bytes <= 0L) return@mapNotNull null
            SdPausedDownload(key, sidecar, bytes)
        }
    }

    private fun ensureDir(): File {
        if (!directory.exists()) directory.mkdirs()
        return directory
    }
}
