package nl.xiro.xplorerv.diag

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DiagnosticEntry(
    val timestampMs: Long,
    val level: String,
    val title: String,
    val detail: String,
) {
    fun formatted(): String {
        val time = TIME_FORMAT.format(Date(timestampMs))
        return "[$time] $level  $title\n$detail"
    }

    companion object {
        private val TIME_FORMAT = SimpleDateFormat("HH:mm:ss.SSS", Locale.forLanguageTag("nl-NL"))
    }
}

object DiagnosticLog {
    private val entries = java.util.concurrent.CopyOnWriteArrayList<DiagnosticEntry>()

    fun record(level: String, title: String, detail: String) {
        entries += DiagnosticEntry(System.currentTimeMillis(), level, title, detail)
        if (entries.size > 200) entries.removeAt(0)
        nl.xiro.xplorerv.telemetry.LinkEventLog.record("gps", level.lowercase(), "$title: $detail")
    }

    fun snapshot(): List<DiagnosticEntry> = entries.toList()

    fun lastError(): String? = entries.lastOrNull { it.level == "FOUT" }?.detail
}

object DiagnosticReport {
    fun render(entries: List<DiagnosticEntry>, dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        if (entries.isEmpty()) return if (dutch) "Nog geen diagnoselog." else "No diagnostic log yet."
        val locale = if (dutch) Locale.forLanguageTag("nl-NL") else Locale.US
        return buildString {
            appendLine(if (dutch) "XIRO V Companion — diagnoserapport" else "XIRO V Companion — diagnostic report")
            appendLine(
                (if (dutch) "Gegenereerd: " else "Generated: ") +
                    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", locale).format(Date()),
            )
            if (dutch) {
                appendLine("Let op: passieve UDP 6800-telemetrie is actief. Onbevestigde velden (hoogte, satellieten, pitch/roll, snelheid) blijven — of kandidaat.")
                appendLine("Link: UDP stale-drempel 1,5 s. TCP 6660 peer-close is normaal. [t204u] 192.168.2.254:6666 en :6662 bleven 46 s open; :6660 sloot elke 5,01–5,05 s (7×), reconnect ~1,5 s, 0 passieve frames. Geen speculatieve FC-bytes. RTSP/HTTP/UDP drops staan hieronder. GPS/Home blijven standaard gewist.")
                appendLine("GPS-veilig: groene duim alleen bij b[23]≥5 (voorlopige drempel), verse eindige GPS+Home, geen sprong/drift. Anders rood kruis.")
            } else {
                appendLine("Passive UDP 6800 telemetry is active. Unconfirmed fields (altitude, satellites, pitch/roll, speed) stay — or candidate.")
                appendLine("Link: UDP stale threshold 1.5 s. TCP 6660 peer-close is normal. [t204u] 192.168.2.254:6666 and :6662 stayed open 46 s; :6660 closed every 5.01–5.05 s (7×), reconnect ~1.5 s, 0 passive frames. No speculative FC bytes. RTSP/HTTP/UDP drops are listed below. GPS/Home stay redacted by default.")
                appendLine("GPS safe: green thumb only with b[23]≥5 (tentative threshold), fresh finite GPS+Home, and no jump/drift. Otherwise a red cross.")
            }
            appendLine(nl.xiro.xplorerv.telemetry.LinkEventLog.render())
            appendLine(if (dutch) "Tijd-sync:" else "Time sync:")
            appendLine(nl.xiro.xplorerv.net.TimeSyncLog.render())
            appendLine()
            entries.forEach { entry ->
                appendLine(entry.formatted())
                appendLine()
            }
        }.trimEnd()
    }
}
