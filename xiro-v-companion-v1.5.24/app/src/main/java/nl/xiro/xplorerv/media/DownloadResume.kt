package nl.xiro.xplorerv.media

/**
 * D3: resume only when the remote object is unchanged.
 * 200 instead of 206, a mismatched Content-Range, ETag, or Last-Modified restarts from byte 0.
 */
object DownloadResume {
    data class Validators(
        val etag: String? = null,
        val lastModified: String? = null,
    )

    enum class Decision {
        APPEND,
        RESTART,
        REJECT_RANGE,
    }

    fun decide(
        offset: Long,
        code: Int,
        contentRange: String?,
        stored: Validators,
        responseEtag: String?,
        responseLastModified: String?,
    ): Decision {
        if (offset <= 0L) return Decision.APPEND
        if (code == 200) return Decision.RESTART
        if (code != 206) return Decision.REJECT_RANGE
        if (!HttpRange.matchesOffset(contentRange, offset)) return Decision.RESTART
        if (!sameValidator(stored.etag, responseEtag)) return Decision.RESTART
        if (!sameValidator(stored.lastModified, responseLastModified)) return Decision.RESTART
        return Decision.APPEND
    }

    fun sameValidator(stored: String?, incoming: String?): Boolean {
        val left = stored?.trim().orEmpty()
        val right = incoming?.trim().orEmpty()
        if (left.isEmpty() || right.isEmpty()) return true
        return left == right
    }
}
