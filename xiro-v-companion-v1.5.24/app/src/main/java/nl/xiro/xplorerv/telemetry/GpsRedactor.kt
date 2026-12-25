package nl.xiro.xplorerv.telemetry

/**
 * Wist GPS uit UDP 6800-frames en JSONL-captures zonder de overige telemetrie te wijzigen.
 * Bij gpsRedacted=true gaan zowel drone-GPS b[3..10] als Home-GPS b[11..18] altijd naar 00.
 */
object GpsRedactor {
    private val hexField = Regex("\"hex\"\\s*:\\s*\"([0-9a-fA-F]*)\"")
    private val locationField = Regex(
        ",?\\s*\"(?:lat|lon|latitude|longitude|homeLatitude|homeLongitude|home_lat|home_lon)\"\\s*:\\s*(?:\"[^\"]*\"|-?\\d+(?:\\.\\d+)?)",
    )
    private val looseCoord = Regex("(?<![0-9A-Fa-f])-?\\d{1,3}\\.\\d{4,}(?![0-9A-Fa-f])")

    fun redactUdp6800Frame(frame: ByteArray): ByteArray {
        val copy = frame.copyOf()
        zeroGpsBytes(copy)
        if (copy.size == XiroTelemetryDecoder.FRAME_LEN && hasUdp6800Header(copy)) {
            copy[97] = XiroTelemetryDecoder.checksum(copy).toByte()
        }
        return copy
    }

    fun redactCaptureJsonl(text: String): String {
        if (text.isBlank()) return text
        return text.lineSequence().joinToString("\n") { redactCaptureJsonlLine(it) }
    }

    fun redactCaptureJsonlLine(line: String): String {
        if (line.isBlank()) return line
        var out = stripLocationFields(line)
        val hex = hexField.find(out)?.groupValues?.get(1)
        if (hex != null) {
            val raw = decodeHex(hex)
            if (raw != null) {
                val redacted = redactUdp6800Frame(raw).joinToString("") { "%02x".format(it) }
                out = hexField.replace(out, "\"hex\":\"$redacted\"")
            }
            if (!out.contains("\"gps_redacted\"")) {
                out = insertFlag(out)
            }
        }
        return out
    }

    fun previewHex(hex: String?, masked: Boolean, max: Int = 32): String {
        if (hex.isNullOrBlank()) return "—"
        val truncated = hex.endsWith("...")
        val raw = decodeHex(hex.removeSuffix("...")) ?: return if (masked) maskLooseHex(hex) else hex
        val shown = if (masked) redactPreviewFrame(raw) else raw
        val preview = TelemetryJsonl.hexPreview(shown, max)
        return if (truncated && !preview.endsWith("...")) "$preview..." else preview
    }

    fun redactPreviewFrame(frame: ByteArray): ByteArray {
        val copy = frame.copyOf()
        zeroGpsBytes(copy)
        if (copy.size == XiroTelemetryDecoder.FRAME_LEN && hasUdp6800Header(copy)) {
            copy[97] = XiroTelemetryDecoder.checksum(copy).toByte()
        }
        return copy
    }

    fun redactHexLog(text: String): String {
        if (text.isBlank()) return text
        return text.lineSequence().joinToString("\n") { line ->
            val trimmed = line.trim()
            val raw = decodeHex(trimmed)
            if (raw == null) {
                sanitizeText(line)
            } else {
                redactUdp6800Frame(raw).joinToString("") { "%02x".format(it) }
            }
        }
    }

    fun sanitizeText(text: String): String {
        if (text.isBlank()) return text
        return text.lineSequence().joinToString("\n") { line ->
            val trimmed = line.trim()
            val raw = decodeHex(trimmed)
            when {
                raw != null -> redactUdp6800Frame(raw).joinToString("") { "%02x".format(it) }
                hexField.containsMatchIn(line) -> redactCaptureJsonlLine(line)
                else -> looseCoord.replace(stripLocationFields(line), "••.••••")
            }
        }
    }

    fun isValidUdp6800(frame: ByteArray): Boolean {
        if (frame.size != XiroTelemetryDecoder.FRAME_LEN) return false
        if (!hasUdp6800Header(frame)) return false
        return XiroTelemetryDecoder.checksum(frame) == (frame[97].toInt() and 0xFF)
    }

    private fun zeroGpsBytes(copy: ByteArray) {
        if (copy.size <= 3) return
        if (copy.size >= 3 && !looksLikeUdp6800Prefix(copy) && copy.size != XiroTelemetryDecoder.FRAME_LEN) {
            if (!hasUdp6800Header(copy) && copy.size < 11) return
        }
        val lastDrone = minOf(10, copy.lastIndex)
        if (lastDrone >= 3) {
            for (i in 3..lastDrone) copy[i] = 0
        }
        if (copy.size > 11) {
            val lastHome = minOf(18, copy.lastIndex)
            for (i in 11..lastHome) copy[i] = 0
        }
    }

    private fun looksLikeUdp6800Prefix(frame: ByteArray): Boolean {
        if (frame.isEmpty()) return false
        if ((frame[0].toInt() and 0xFF) != XiroTelemetryDecoder.HEADER_SYNC) return false
        if (frame.size > 1 && (frame[1].toInt() and 0xFF) != XiroTelemetryDecoder.HEADER_LEN) return false
        if (frame.size > 2 && (frame[2].toInt() and 0xFF) != XiroTelemetryDecoder.HEADER_MSG) return false
        return true
    }

    private fun hasUdp6800Header(frame: ByteArray): Boolean {
        if (frame.size < 3) return false
        return (frame[0].toInt() and 0xFF) == XiroTelemetryDecoder.HEADER_SYNC &&
            (frame[1].toInt() and 0xFF) == XiroTelemetryDecoder.HEADER_LEN &&
            (frame[2].toInt() and 0xFF) == XiroTelemetryDecoder.HEADER_MSG
    }

    private fun stripLocationFields(line: String): String {
        var out = locationField.replace(line, "")
        out = out.replace("{,", "{").replace(",}", "}")
        return out
    }

    private fun insertFlag(line: String): String {
        val trimmed = line.trimEnd()
        return if (trimmed.endsWith("}")) {
            trimmed.dropLast(1) + ",\"gps_redacted\":true}"
        } else {
            trimmed
        }
    }

    private fun maskLooseHex(hex: String): String {
        val compact = hex.removeSuffix("...")
        if (compact.length < 8) return hex
        if (!compact.startsWith("0a6201", ignoreCase = true)) return hex
        val chars = compact.lowercase().toCharArray()
        fun zeroBytes(from: Int, to: Int) {
            for (i in from..to) {
                val at = i * 2
                if (at + 1 < chars.size) {
                    chars[at] = '0'
                    chars[at + 1] = '0'
                }
            }
        }
        zeroBytes(3, 10)
        zeroBytes(11, 18)
        val masked = String(chars)
        return if (hex.endsWith("...")) "$masked..." else masked
    }

    private fun decodeHex(hex: String): ByteArray? {
        if (hex.isEmpty() || hex.length % 2 != 0) return null
        if (hex.any { it !in "0123456789abcdefABCDEF" }) return null
        return hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }
}
