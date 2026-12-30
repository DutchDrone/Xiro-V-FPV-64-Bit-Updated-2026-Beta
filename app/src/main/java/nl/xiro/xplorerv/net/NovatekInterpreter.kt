package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.UiLanguage

data class NovatekNumericReading(
    val cmd: Int,
    val rawStatus: String?,
    val rawValue: String?,
    val numericValue: Long?,
    val dutchSummary: String,
    val supported: Boolean,
    val error: Boolean,
)

object NovatekInterpreter {
    fun supportedCommandIds(parsed: NovatekParseResult): List<Int> {
        return parsed.commands.mapNotNull { it.cmd?.trim()?.toIntOrNull() }.distinct()
    }

    fun firstValue(parsed: NovatekParseResult, cmd: Int): NovatekCmdStatus? {
        return parsed.commands.firstOrNull { it.cmd?.trim() == cmd.toString() }
            ?: parsed.commands.firstOrNull()
    }

    fun interpretNumeric(
        cmd: Int,
        parsed: NovatekParseResult,
        httpError: String?,
        dutch: Boolean = UiLanguage.dutch,
    ): NovatekNumericReading {
        if (httpError != null) {
            return NovatekNumericReading(
                cmd = cmd,
                rawStatus = null,
                rawValue = null,
                numericValue = null,
                dutchSummary = if (dutch) "Geen antwoord: $httpError" else "No answer: $httpError",
                supported = false,
                error = true,
            )
        }
        val entry = firstValue(parsed, cmd)
        if (entry == null) {
            return NovatekNumericReading(
                cmd = cmd,
                rawStatus = null,
                rawValue = null,
                numericValue = null,
                dutchSummary = if (dutch) {
                    "Geen herkenbare XML voor cmd=$cmd. Ruwe response blijft zichtbaar."
                } else {
                    "No recognizable XML for cmd=$cmd. Raw response stays visible."
                },
                supported = false,
                error = true,
            )
        }
        val statusInt = entry.status?.toIntOrNull()
        val valueText = entry.value ?: entry.status
        val numeric = entry.value?.toLongOrNull() ?: entry.status?.toLongOrNull()
        val failed = statusInt != null && statusInt < 0
        val summary = when {
            failed -> if (dutch) {
                "Camera meldt fout/niet ondersteund voor cmd=$cmd (Status=${entry.status})."
            } else {
                "Camera reports error/unsupported for cmd=$cmd (Status=${entry.status})."
            }
            cmd == NovatekCommands.FREE_PIC_NUM && numeric != null ->
                if (dutch) "Resterende foto's volgens camera: $numeric" else "Remaining photos according to camera: $numeric"
            cmd == NovatekCommands.DISK_FREE && numeric != null ->
                if (dutch) {
                    "Vrije SD-ruimte volgens camera: ${formatBytes(numeric, dutch)} ($numeric bytes)"
                } else {
                    "Free SD space according to camera: ${formatBytes(numeric, dutch)} ($numeric bytes)"
                }
            cmd == NovatekCommands.CAMERA_BATTERY && numeric != null ->
                if (dutch) {
                    "Novatek-accuregister cmd=3019: ${batteryLabel(numeric.toInt(), dutch)} (waarde $numeric). Dit is niet de I2C-vluchtaccu; de camera heeft geen aparte accu."
                } else {
                    "Novatek battery register cmd=3019: ${batteryLabel(numeric.toInt(), dutch)} (value $numeric). This is not the I2C flight battery; the camera has no separate battery."
                }
            numeric != null -> "cmd=$cmd Status=${entry.status ?: "-"} Value=$numeric"
            else -> "cmd=$cmd Status=${entry.status ?: "-"} Value=${entry.value ?: "-"} String=${entry.stringValue ?: "-"}"
        }
        return NovatekNumericReading(
            cmd = cmd,
            rawStatus = entry.status,
            rawValue = valueText,
            numericValue = numeric,
            dutchSummary = summary,
            supported = !failed,
            error = failed,
        )
    }

    fun batteryLabel(value: Int, dutch: Boolean = UiLanguage.dutch): String = when (value) {
        0 -> if (dutch) "vol" else "full"
        1 -> "medium"
        2 -> if (dutch) "laag" else "low"
        3 -> if (dutch) "leeg" else "empty"
        4 -> if (dutch) "uitgeput" else "exhausted"
        5 -> if (dutch) "laden" else "charging"
        else -> if (dutch) "onbekende firmwarewaarde" else "unknown firmware value"
    }

    fun formatBytes(bytes: Long, dutch: Boolean = UiLanguage.dutch): String {
        val locale = if (dutch) java.util.Locale.forLanguageTag("nl-NL") else java.util.Locale.US
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(locale, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(locale, "%.1f MB", mb)
        return nl.xiro.xplorerv.net.StorageFormat.decimalAndBinary(bytes, dutch)
    }

    fun capabilitySummary(supported: List<Int>, dutch: Boolean = UiLanguage.dutch): String {
        if (supported.isEmpty()) {
            return if (dutch) {
                "cmd=3002 gaf geen commandolijst. Extra functies blijven optioneel en worden niet als ondersteund getoond."
            } else {
                "cmd=3002 returned no command list. Extra functions stay optional and are not shown as supported."
            }
        }
        val known = NovatekCommands.catalog.map { it.first }.toSet()
        val listedKnown = supported.filter { it in known }
        val unknown = supported.filter { it !in known }
        return buildString {
            if (dutch) {
                append("Camera meldt ${supported.size} ondersteunde commando's.")
            } else {
                append("Camera reports ${supported.size} supported commands.")
            }
            if (listedKnown.isNotEmpty()) {
                append(if (dutch) " Bekend in deze app: " else " Known in this app: ")
                append(listedKnown.joinToString(", ") { "$it (${NovatekCommands.label(it, dutch)})" })
                append('.')
            }
            if (unknown.isNotEmpty()) {
                append(if (dutch) " Overige firmware-IDs: " else " Other firmware IDs: ")
                append(unknown.joinToString(", "))
                append('.')
            }
        }
    }

    fun gateNote(cmd: Int, supported: Set<Int>?, dutch: Boolean = UiLanguage.dutch): String? {
        if (supported == null) {
            return if (dutch) {
                "Nog geen cmd=3002-lijst. Dit commando wordt eerlijk getest; een fout betekent geen ondersteuning."
            } else {
                "No cmd=3002 list yet. This command is tested honestly; an error means no support."
            }
        }
        return if (cmd in supported) {
            null
        } else if (dutch) {
            "cmd=$cmd staat niet in de cmd=3002-lijst van deze camera. De knop blijft beschikbaar om de echte firmware-response te zien."
        } else {
            "cmd=$cmd is not in this camera's cmd=3002 list. The button stays available to show the real firmware response."
        }
    }

    fun unsupportedWriteNote(
        cmd: Int,
        supported: Set<Int>?,
        firmware: String? = VERIFIED_XPLORER_V_FIRMWARE,
        dutch: Boolean = UiLanguage.dutch,
    ): String? {
        if (cmd == NovatekCommands.IMAGE_FLIP || cmd == NovatekCommands.MOVIE_BITRATE) {
            if (supported != null && cmd in supported) return null
            return if (dutch) {
                "cmd=$cmd is uitgeschakeld: firmware ${firmware ?: VERIFIED_XPLORER_V_FIRMWARE} meldt dit commando niet in cmd=3002."
            } else {
                "cmd=$cmd is disabled: firmware ${firmware ?: VERIFIED_XPLORER_V_FIRMWARE} does not list this command in cmd=3002."
            }
        }
        if (supported == null || cmd in supported) return null
        return if (dutch) {
            "cmd=$cmd staat niet in de cmd=3002-lijst van deze camera. De schrijfknop blijft uit."
        } else {
            "cmd=$cmd is not in this camera's cmd=3002 list. The write button stays off."
        }
    }

    const val VERIFIED_XPLORER_V_FIRMWARE = "UG3300_C_FW_4.9.1_150827_H"
}
