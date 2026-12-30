package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.UiCopy

object RecordCapacity {
    fun remainingMinutes(seconds: Long?): String? {
        if (seconds == null || seconds < 0L) return null
        val minutes = seconds / 60.0
        return if (minutes >= 10.0) {
            minutes.toInt().toString()
        } else {
            String.format(java.util.Locale.US, "%.1f", minutes)
        }
    }

    fun sdEstimateSeconds(freeBytes: Long?, kbPerSec: String?): Long? {
        val kb = BitrateMath.parseKbPerSec(kbPerSec) ?: return null
        if (freeBytes == null || freeBytes <= 0L || kb <= 0.0) return null
        val bytesPerSec = kb * 1024.0
        return (freeBytes / bytesPerSec).toLong()
    }

    fun remainingEstimateLabel(freeBytes: Long?, kbPerSec: String?): String {
        val seconds = sdEstimateSeconds(freeBytes, kbPerSec) ?: return "—"
        val minutes = seconds / 60
        return "~${minutes}m"
    }

    fun cardNote(
        recordSeconds: Long?,
        freeSdBytes: Long?,
        bitrateKbPerSec: String?,
        dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch,
    ): String {
        val minutes = remainingMinutes(recordSeconds)
        val sdMinutes = remainingMinutes(sdEstimateSeconds(freeSdBytes, bitrateKbPerSec))
        val sdText = freeSdBytes?.let { FpvSdFormat.compact(it) } ?: "—"
        return UiCopy.t(
            "cmd=2009 resterend: ${recordSeconds ?: "—"} s (${minutes ?: "—"} min). cmd=3017 vrij: $sdText" +
                (sdMinutes?.let { " (~$it min bij huidige bitrate)" } ?: "") + ".",
            "cmd=2009 remaining: ${recordSeconds ?: "—"} s (${minutes ?: "—"} min). cmd=3017 free: $sdText" +
                (sdMinutes?.let { " (~$it min at current bitrate)" } ?: "") + ".",
            dutch,
        )
    }
}

private object FpvSdFormat {
    fun compact(bytes: Long): String {
        return StorageFormat.decimalAndBinary(bytes, dutch = false)
    }
}
