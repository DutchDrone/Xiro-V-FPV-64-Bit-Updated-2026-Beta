package nl.xiro.xplorerv.media

import nl.xiro.xplorerv.net.NovatekFileEntry
import java.util.Locale

enum class SdFileFilter { ALL, VIDEOS, PHOTOS }

object SdFiles {
    fun isSafeCameraToken(value: String?): Boolean {
        val raw = value?.trim().orEmpty()
        if (raw.isEmpty()) return false
        if (raw.contains("..")) return false
        if (raw.contains("://")) return false
        if (raw.startsWith("http:", ignoreCase = true) || raw.startsWith("https:", ignoreCase = true)) return false
        if (raw.startsWith("file:", ignoreCase = true) || raw.startsWith("content:", ignoreCase = true)) return false
        return raw.none { ch -> ch.code < 32 || ch.code == 127 || ch == '\u0000' }
    }

    fun isSafeCameraPath(fpath: String?, name: String?): Boolean {
        val pathOk = fpath.isNullOrBlank() || isSafeCameraToken(fpath)
        val nameOk = name.isNullOrBlank() || isSafeCameraToken(name)
        if (!pathOk || !nameOk) return false
        return !fpath.isNullOrBlank() || !name.isNullOrBlank()
    }

    fun isVideo(file: NovatekFileEntry): Boolean = isVideoName(file.name ?: file.fpath)

    fun isPhoto(file: NovatekFileEntry): Boolean = isPhotoName(file.name ?: file.fpath)

    fun isVideoName(name: String?): Boolean {
        val lower = name?.lowercase(Locale.US).orEmpty()
        return lower.endsWith(".mov") || lower.endsWith(".mp4") || lower.endsWith(".avi")
    }

    fun isPhotoName(name: String?): Boolean {
        val lower = name?.lowercase(Locale.US).orEmpty()
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
    }

    fun matches(file: NovatekFileEntry, filter: SdFileFilter): Boolean = when (filter) {
        SdFileFilter.ALL -> true
        SdFileFilter.VIDEOS -> isVideo(file)
        SdFileFilter.PHOTOS -> isPhoto(file)
    }

    fun counts(files: List<NovatekFileEntry>): Triple<Int, Int, Int> {
        val videos = files.count { isVideo(it) }
        val photos = files.count { isPhoto(it) }
        return Triple(files.size, videos, photos)
    }

    fun sizeMbLabel(sizeBytes: String?, dutch: Boolean): String {
        val bytes = sizeBytes?.toLongOrNull() ?: return "—"
        val mb = bytes / (1024.0 * 1024.0)
        val locale = if (dutch) Locale.forLanguageTag("nl-NL") else Locale.US
        return String.format(locale, "%.2f MB", mb)
    }

    fun progressLabel(readBytes: Long, totalBytes: Long?, speedBps: Long, dutch: Boolean): String {
        val locale = if (dutch) Locale.forLanguageTag("nl-NL") else Locale.US
        val readMb = readBytes / (1024.0 * 1024.0)
        val total = totalBytes?.takeIf { it > 0 }?.let { it / (1024.0 * 1024.0) }
        val pct = if (totalBytes != null && totalBytes > 0) {
            ((readBytes * 100.0) / totalBytes).coerceIn(0.0, 100.0)
        } else {
            null
        }
        val speed = if (speedBps >= 1024L * 1024L) {
            String.format(locale, "%.2f MB/s", speedBps / (1024.0 * 1024.0))
        } else {
            String.format(locale, "%.0f KB/s", speedBps / 1024.0)
        }
        val totalText = total?.let { String.format(locale, " / %.2f MB", it) }.orEmpty()
        val pctText = pct?.let { String.format(locale, " · %.0f%%", it) }.orEmpty()
        val eta = etaLabel(readBytes, totalBytes, speedBps, dutch)
        return String.format(locale, "%.2f MB%s%s · %s%s", readMb, totalText, pctText, speed, eta)
    }

    fun etaLabel(readBytes: Long, totalBytes: Long?, speedBps: Long, dutch: Boolean): String {
        if (totalBytes == null || totalBytes <= readBytes || speedBps <= 0L) return ""
        val seconds = ((totalBytes - readBytes) / speedBps).coerceAtLeast(1L)
        return if (dutch) " · ~${seconds}s" else " · ~${seconds}s"
    }

    fun pausedLabel(readBytes: Long, totalBytes: Long?, dutch: Boolean): String {
        val locale = if (dutch) Locale.forLanguageTag("nl-NL") else Locale.US
        val readMb = readBytes / (1024.0 * 1024.0)
        val total = totalBytes?.takeIf { it > 0 }?.let { it / (1024.0 * 1024.0) }
        return if (total != null) {
            String.format(locale, "%.2f / %.2f MB", readMb, total)
        } else {
            String.format(locale, "%.2f MB", readMb)
        }
    }
}
