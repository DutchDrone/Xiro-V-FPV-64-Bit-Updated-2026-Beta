package nl.xiro.xplorerv.net

import java.net.URI

data class RtspUrlParts(
    val raw: String,
    val scheme: String,
    val host: String,
    val port: Int,
    val path: String,
)

data class RtspParsedResponse(
    val statusLine: String?,
    val statusCode: Int?,
    val reason: String?,
    val headers: Map<String, String>,
    val body: String,
    val raw: String,
    val parseNote: String?,
)

object RtspDiagnostics {
    val USER_AGENT: String
        get() = userAgent()

    fun userAgent(): String {
        val version = runCatching { nl.xiro.xplorerv.BuildConfig.VERSION_NAME }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: "1.5.24"
        return "XIRO-V-Companion/$version"
    }

    fun parseUrl(rtspUrl: String): RtspUrlParts? {
        return try {
            val uri = URI(rtspUrl.trim())
            val scheme = uri.scheme ?: return null
            if (!scheme.equals("rtsp", true) && !scheme.equals("rtspt", true)) return null
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else 554
            val path = when {
                uri.rawPath.isNullOrBlank() -> "/"
                else -> uri.rawPath + (uri.rawQuery?.let { "?$it" } ?: "")
            }
            RtspUrlParts(rtspUrl.trim(), scheme.lowercase(), host, port, path)
        } catch (_: Exception) {
            null
        }
    }

    fun buildRequest(method: String, parts: RtspUrlParts, cseq: Int, extraHeaders: Map<String, String> = emptyMap()): String {
        val target = "${parts.scheme}://${parts.host}:${parts.port}${parts.path}"
        val builder = StringBuilder()
        builder.append(method.uppercase()).append(' ').append(target).append(" RTSP/1.0\r\n")
        builder.append("CSeq: ").append(cseq).append("\r\n")
        builder.append("User-Agent: ").append(USER_AGENT).append("\r\n")
        extraHeaders.forEach { (key, value) ->
            builder.append(key).append(": ").append(value).append("\r\n")
        }
        builder.append("\r\n")
        return builder.toString()
    }

    fun parseResponse(rawInput: String?): RtspParsedResponse {
        val raw = rawInput.orEmpty()
        if (raw.isBlank()) {
            return RtspParsedResponse(
                statusLine = null,
                statusCode = null,
                reason = null,
                headers = emptyMap(),
                body = "",
                raw = raw,
                parseNote = t("Lege RTSP-response.", "Empty RTSP response."),
            )
        }
        val normalized = raw.replace("\r\n", "\n")
        val headerAndBody = normalized.split("\n\n", limit = 2)
        val headerBlock = headerAndBody[0]
        val body = headerAndBody.getOrElse(1) { "" }
        val lines = headerBlock.split('\n').map { it.trimEnd('\r') }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) {
            return RtspParsedResponse(null, null, null, emptyMap(), body, raw, t("Geen RTSP-statusregel.", "No RTSP status line."))
        }
        val statusLine = lines.first()
        val statusMatch = Regex("^RTSP/\\d\\.\\d\\s+(\\d{3})(?:\\s+(.*))?$", RegexOption.IGNORE_CASE)
            .find(statusLine)
        val headers = linkedMapOf<String, String>()
        lines.drop(1).forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                val key = line.substring(0, idx).trim()
                val value = line.substring(idx + 1).trim()
                headers[key] = value
            }
        }
        return RtspParsedResponse(
            statusLine = statusLine,
            statusCode = statusMatch?.groupValues?.get(1)?.toIntOrNull(),
            reason = statusMatch?.groupValues?.getOrNull(2)?.ifBlank { null },
            headers = headers,
            body = body,
            raw = raw,
            parseNote = if (statusMatch == null) t("Statusregel is geen geldige RTSP-response.", "Status line is not a valid RTSP response.") else null,
        )
    }

    fun formatDiagnostic(
        method: String,
        url: String,
        latencyMs: Long,
        parsed: RtspParsedResponse?,
        error: String?,
    ): String {
        val builder = StringBuilder()
        builder.append(method).append(' ').append(url).append('\n')
        builder.append("Latency: ").append(latencyMs).append(" ms\n")
        if (error != null) {
            builder.append(t("Fout: ", "Error: ")).append(error).append('\n')
        }
        if (parsed != null) {
            builder.append("Status: ").append(parsed.statusLine ?: t("(geen statusregel)", "(no status line)")).append('\n')
            if (parsed.parseNote != null) {
                builder.append("Parse: ").append(parsed.parseNote).append('\n')
            }
            parsed.headers.forEach { (key, value) ->
                builder.append(key).append(": ").append(value).append('\n')
            }
            if (parsed.body.isNotBlank()) {
                builder.append('\n').append(parsed.body.trim()).append('\n')
            }
        }
        return builder.toString().trimEnd()
    }

    private fun t(dutch: String, english: String): String =
        nl.xiro.xplorerv.data.UiCopy.t(dutch, english)
}
