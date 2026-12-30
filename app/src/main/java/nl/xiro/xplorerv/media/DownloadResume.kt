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
        RANGE_NOT_SATISFIABLE,
        TRANSIENT,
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
        if (HttpRange.isRangeNotSatisfiable(code)) return Decision.RANGE_NOT_SATISFIABLE
        if (code in 500..599) return Decision.TRANSIENT
        if (code == 200) return Decision.RESTART
        if (code != 206) return Decision.REJECT_RANGE
        if (!HttpRange.matchesOffset(contentRange, offset)) return Decision.RESTART
        if (!confirmsSameVersion(stored, responseEtag, responseLastModified)) return Decision.RESTART
        return Decision.APPEND
    }

    fun sameValidator(stored: String?, incoming: String?): Boolean {
        val left = stored?.trim().orEmpty()
        val right = incoming?.trim().orEmpty()
        if (left.isEmpty() || right.isEmpty()) return false
        return left == right
    }

    fun confirmsSameVersion(
        stored: Validators,
        responseEtag: String?,
        responseLastModified: String?,
    ): Boolean {
        val storedEtag = stored.etag?.trim().orEmpty()
        val storedModified = stored.lastModified?.trim().orEmpty()
        val incomingEtag = responseEtag?.trim().orEmpty()
        val incomingModified = responseLastModified?.trim().orEmpty()
        if (storedEtag.isNotEmpty() && incomingEtag.isNotEmpty() && storedEtag != incomingEtag) return false
        if (storedModified.isNotEmpty() && incomingModified.isNotEmpty() && storedModified != incomingModified) return false
        val etagMatch = storedEtag.isNotEmpty() && incomingEtag.isNotEmpty() && storedEtag == incomingEtag
        val modifiedMatch = storedModified.isNotEmpty() && incomingModified.isNotEmpty() && storedModified == incomingModified
        return etagMatch || modifiedMatch
    }
}
