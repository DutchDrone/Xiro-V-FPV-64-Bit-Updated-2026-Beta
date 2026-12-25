package nl.xiro.xplorerv.net

object SdFormat {
    const val TIMEOUT_MS = 30_000

    fun canStart(connected: Boolean, recording: Boolean, busy: Boolean): Boolean {
        return connected && !recording && !busy
    }

    fun recordingFromStatus(chips: List<String>, recordingGuess: Boolean = false): Boolean {
        val rec = chips.firstOrNull { it.startsWith("2016=") }?.substringAfter("=")?.toLongOrNull()
        if (rec != null) return rec != 0L
        return recordingGuess
    }

    fun parseStatus(xml: String?): Int? {
        val parsed = NovatekXmlParser.parse(xml)
        val match = parsed.commands.firstOrNull { it.cmd == NovatekCommands.FORMAT_SD.toString() }
            ?: parsed.commands.firstOrNull()
        return match?.status?.toIntOrNull()
    }

    fun succeeded(status: Int?): Boolean = status == 0
}
