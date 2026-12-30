package nl.xiro.xplorerv.net

/**
 * Read-only camera identity used only to confirm drone Wi-Fi.
 * The sole command for this purpose is cmd=3012 (firmware version).
 */
object NovatekIdentity {
    const val COMMAND = NovatekCommands.VERSION
    const val MAX_BODY_CHARS = 8_192

    fun identityUrl(cameraIp: String): String =
        NovatekUrlBuilder.commandUrl(cameraIp, COMMAND)

    fun isGenuineResponse(httpCode: Int?, body: String?): Boolean {
        if (httpCode == null || httpCode !in 200..299) return false
        val raw = body?.trim().orEmpty()
        if (raw.isEmpty() || raw.length > MAX_BODY_CHARS) return false
        if (looksLikeHtml(raw)) return false
        val parsed = NovatekXmlParser.parse(raw)
        if (!parsed.wellFormedXml) return false
        if (!parsed.rootTag.equals("Function", ignoreCase = true)) return false
        val match = parsed.commands.firstOrNull { it.cmd?.trim() == COMMAND.toString() } ?: return false
        if (match.status?.trim() != "0") return false
        val firmware = match.stringValue?.trim().orEmpty().ifBlank { match.value?.trim().orEmpty() }
        return isXiroFirmware(firmware)
    }

    fun isXiroFirmware(firmware: String): Boolean {
        val value = firmware.trim()
        if (value.isEmpty()) return false
        return value.startsWith("UG3300") || value.contains("NT966")
    }

    private fun looksLikeHtml(body: String): Boolean {
        val lower = body.lowercase()
        return lower.contains("<html") || lower.contains("<!doctype html")
    }
}
