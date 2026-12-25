package nl.xiro.xplorerv.net

/**
 * cmd=2013 / cmd=2014 report the bitrate in `<String>` or `<Value>`.
 * `<Status>` is the Novatek result code, not KB/s. Treating Status as bitrate
 * made every stream preset look identical when the camera omitted String.
 */
object BitrateReadback {
    fun kbPerSec(parsed: NovatekParseResult, cmd: Int): String? {
        val entry = parsed.commands.firstOrNull { it.cmd?.trim() == cmd.toString() }
            ?: parsed.commands.firstOrNull()
            ?: return null
        return usable(entry.stringValue) ?: usable(entry.value)
    }

    fun kbPerSec(result: HttpProbeResult, cmd: Int): String? {
        if (result.error != null) return null
        return kbPerSec(NovatekXmlParser.parse(result.body), cmd)
    }

    private fun usable(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val number = value.toDoubleOrNull() ?: return null
        if (!number.isFinite() || number <= 0.0) return null
        return if (number == number.toLong().toDouble()) number.toLong().toString() else value
    }
}
