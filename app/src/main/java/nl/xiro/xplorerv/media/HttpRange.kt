package nl.xiro.xplorerv.media

data class ContentRange(
    val start: Long,
    val end: Long,
    val total: Long?,
)

object HttpRange {
    fun parse(header: String?): ContentRange? {
        val raw = header?.trim().orEmpty()
        if (!raw.startsWith("bytes", ignoreCase = true)) return null
        val body = raw.substringAfter("bytes").trim()
        val span = body.substringBefore("/")
        val totalText = body.substringAfter("/", missingDelimiterValue = "").trim()
        val start = span.substringBefore("-").toLongOrNull() ?: return null
        val end = span.substringAfter("-", missingDelimiterValue = "").toLongOrNull() ?: return null
        val total = totalText.takeIf { it.isNotBlank() && it != "*" }?.toLongOrNull()
        return ContentRange(start, end, total)
    }

    fun matchesOffset(header: String?, offset: Long): Boolean {
        val parsed = parse(header) ?: return false
        return parsed.start == offset
    }

    fun isRangeNotSatisfiable(code: Int): Boolean = code == 416

    fun unsatisfiedTotal(header: String?): Long? {
        val raw = header?.trim().orEmpty()
        if (!raw.startsWith("bytes", ignoreCase = true)) return parse(header)?.total
        val body = raw.substringAfter("bytes").trim()
        if (body.startsWith("*/")) {
            return body.substringAfter("*/").trim().toLongOrNull()
        }
        return parse(header)?.total
    }
}
