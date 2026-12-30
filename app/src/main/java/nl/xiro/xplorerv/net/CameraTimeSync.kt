package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.AppSettings
import java.util.Date

data class TimeSyncResult(
    val attempted: Boolean,
    val ok: Boolean,
    val message: String,
    val dateXml: String?,
    val timeXml: String?,
)

object CameraTimeSync {
    fun sync(http: DroneHttpClient, settings: AppSettings, now: Date = Date()): TimeSyncResult {
        val date = NovatekTimeFormat.date(now)
        val time = NovatekTimeFormat.time(now)
        val dateUrl = NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.SET_DATE, str = date)
        val timeUrl = NovatekUrlBuilder.commandUrl(settings.cameraIp, NovatekCommands.SET_TIME, str = time)
        val dateResult = http.get(dateUrl, settings.requestTimeoutMs, maxBodyChars = 4000)
        val timeResult = http.get(timeUrl, settings.requestTimeoutMs, maxBodyChars = 4000)
        val dateOk = accepted(dateResult)
        val timeOk = accepted(timeResult)
        val ok = dateOk && timeOk
        val dutch = nl.xiro.xplorerv.data.UiLanguage.dutch
        val message = if (ok) {
            if (dutch) "Tijd gesynchroniseerd ($date $time)" else "Time synchronized ($date $time)"
        } else {
            buildString {
                append(if (dutch) "Tijd-sync mislukt. " else "Time sync failed. ")
                append(summarize("3005", dateResult))
                append(" · ")
                append(summarize("3006", timeResult))
            }
        }
        return TimeSyncResult(
            attempted = true,
            ok = ok,
            message = message,
            dateXml = dateResult.body ?: dateResult.error,
            timeXml = timeResult.body ?: timeResult.error,
        )
    }

    private fun accepted(result: HttpProbeResult): Boolean {
        if (result.error != null || result.code == null) return false
        val parsed = NovatekXmlParser.parse(result.body)
        val status = parsed.commands.firstOrNull()?.status?.toIntOrNull()
        return status == null || status >= 0
    }

    private fun summarize(cmd: String, result: HttpProbeResult): String {
        return when {
            result.error != null -> "cmd=$cmd ${result.error}"
            else -> "cmd=$cmd HTTP ${result.code} ${result.body?.take(180) ?: ""}"
        }
    }
}

object TimeSyncLog {
    @Volatile
    var last: TimeSyncResult? = null

    fun render(): String {
        val result = last ?: return if (nl.xiro.xplorerv.data.UiLanguage.dutch) {
            "Nog geen automatische tijd-sync."
        } else {
            "No automatic time sync yet."
        }
        return buildString {
            appendLine(result.message)
            appendLine("cmd=3005: ${result.dateXml ?: "—"}")
            append("cmd=3006: ${result.timeXml ?: "—"}")
        }
    }
}
