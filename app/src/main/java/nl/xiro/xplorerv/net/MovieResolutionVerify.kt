package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.data.UiLanguage

/**
 * After cmd=2002 (or cmd=2010), report what cmd=3014 / cmd=2009 actually returned.
 * Never treat a write as success unless the camera XML says so.
 */
object MovieResolutionVerify {
    fun cmdValue(parsed: NovatekParseResult, cmd: Int): String? {
        val entry = parsed.commands.firstOrNull { it.cmd?.trim() == cmd.toString() } ?: return null
        return entry.status ?: entry.value ?: entry.stringValue
    }

    fun cmdValuePreferValue(parsed: NovatekParseResult, cmd: Int): String? {
        val entry = parsed.commands.firstOrNull { it.cmd?.trim() == cmd.toString() } ?: return null
        return entry.value ?: entry.stringValue ?: entry.status
    }

    fun writeStatus(parsed: NovatekParseResult, cmd: Int): String? {
        return parsed.commands.firstOrNull { it.cmd?.trim() == cmd.toString() }?.status
            ?: parsed.commands.firstOrNull()?.status
    }

    fun note(
        cmd: Int,
        requestedPar: String,
        writeError: String?,
        writeStatus: String?,
        status3014Error: String?,
        actualFrom3014: String?,
        queried2009: Boolean,
        error2009: String?,
        actual2009: String?,
        dutch: Boolean = UiLanguage.dutch,
    ): String {
        val writeRejected = writeStatus?.toIntOrNull()?.let { it < 0 } == true
        return buildString {
            append(
                UiCopy.t(
                    "Verstuurd cmd=$cmd&par=$requestedPar. ",
                    "Sent cmd=$cmd&par=$requestedPar. ",
                    dutch,
                ),
            )
            when {
                writeError != null -> append(
                    UiCopy.t("Schrijven mislukt: $writeError. ", "Write failed: $writeError. ", dutch),
                )
                writeRejected -> append(
                    UiCopy.t(
                        "Camera gaf Status=$writeStatus. Geen succes aangenomen. ",
                        "Camera returned Status=$writeStatus. Success is not assumed. ",
                        dutch,
                    ),
                )
                writeStatus != null -> append("Status=$writeStatus. ")
            }
            when {
                status3014Error != null -> append(
                    UiCopy.t(
                        "cmd=3014 herlezen mislukt: $status3014Error.",
                        "Re-read of cmd=3014 failed: $status3014Error.",
                        dutch,
                    ),
                )
                actualFrom3014 != null -> append("cmd=3014 $cmd=$actualFrom3014.")
                else -> append(
                    UiCopy.t(
                        "cmd=3014 gaf geen $cmd-waarde.",
                        "cmd=3014 returned no $cmd value.",
                        dutch,
                    ),
                )
            }
            if (queried2009) {
                append(' ')
                when {
                    error2009 != null -> append(
                        UiCopy.t("cmd=2009 mislukt: $error2009.", "cmd=2009 failed: $error2009.", dutch),
                    )
                    actual2009 != null -> append("cmd=2009=$actual2009.")
                    else -> append(
                        UiCopy.t("cmd=2009 gaf geen waarde.", "cmd=2009 returned no value.", dutch),
                    )
                }
            }
            if (actualFrom3014 != null && actualFrom3014 != requestedPar && !writeRejected && writeError == null) {
                append(' ')
                append(
                    UiCopy.t(
                        "De camera meldt $cmd=$actualFrom3014, niet de gevraagde par=$requestedPar.",
                        "The camera reports $cmd=$actualFrom3014, not the requested par=$requestedPar.",
                        dutch,
                    ),
                )
            }
        }.trim()
    }
}
