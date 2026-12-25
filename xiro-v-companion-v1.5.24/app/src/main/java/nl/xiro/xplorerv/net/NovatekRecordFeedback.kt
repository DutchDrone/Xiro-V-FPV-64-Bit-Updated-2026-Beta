package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.UiCopy

object NovatekRecordFeedback {
    fun statusOf(parsed: NovatekParseResult, cmd: Int): Int? {
        val match = parsed.commands.firstOrNull { it.cmd?.trim() == cmd.toString() }
            ?: parsed.commands.firstOrNull()
        return match?.status?.toIntOrNull()
    }

    fun valueOf(parsed: NovatekParseResult, cmd: Int): String? {
        val match = parsed.commands.firstOrNull { it.cmd?.trim() == cmd.toString() } ?: return null
        return match.value ?: match.stringValue ?: match.status
    }

    fun succeeded(result: HttpProbeResult, cmd: Int): Boolean {
        if (result.error != null || result.code == null) return false
        val status = statusOf(NovatekXmlParser.parse(result.body), cmd)
        return status == 0
    }

    fun message(
        cmd: Int,
        result: HttpProbeResult,
        dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch,
    ): String {
        if (result.error != null) {
            return UiCopy.t(
                "cmd=$cmd mislukt: ${result.error}",
                "cmd=$cmd failed: ${result.error}",
                dutch,
            )
        }
        val status = statusOf(NovatekXmlParser.parse(result.body), cmd)
        return when (status) {
            0 -> if (cmd == NovatekCommands.START_MOVIE) {
                UiCopy.t(
                    "opname gestart (camera meldt Status=0); bestandsverificatie volgt na stop",
                    "recording started (camera reports Status=0); file verification pending stop",
                    dutch,
                )
            } else {
                UiCopy.t("cmd=$cmd Status=0", "cmd=$cmd Status=0", dutch)
            }
            -7 -> UiCopy.t("SD-kaart vol (Status=-7).", "SD card full (Status=-7).", dutch)
            -8 -> UiCopy.t("SD-schrijffout (Status=-8).", "SD write error (Status=-8).", dutch)
            -13 -> UiCopy.t("Camera bezet of opdracht mislukt (Status=-13).", "Camera busy or command failed (Status=-13).", dutch)
            -5 -> UiCopy.t("Geen SD-kaart of kaartfout (Status=-5).", "No SD card or card error (Status=-5).", dutch)
            null -> UiCopy.t(
                "cmd=$cmd gaf geen Status. Opname niet als gelukt aangenomen.",
                "cmd=$cmd returned no Status. Recording is not assumed successful.",
                dutch,
            )
            else -> UiCopy.t(
                "Camera gaf Status=$status voor cmd=$cmd. Opname niet als gelukt aangenomen.",
                "Camera returned Status=$status for cmd=$cmd. Recording is not assumed successful.",
                dutch,
            )
        }
    }

    fun fileListBusyWhileRecording(
        status: Int?,
        recording: Boolean,
        dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch,
    ): String? {
        if (status != -3 || !recording) return null
        return UiCopy.t(
            "Bestandenlijst tijdelijk bezet terwijl opname loopt — stop eerst de opname.",
            "File list temporarily busy while recording — stop recording first.",
            dutch,
        )
    }

    fun sdNotReady(dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        return UiCopy.t(
            "Opname niet gestart: cmd=2009 Value=0 (SD vol of niet klaar).",
            "Recording not started: cmd=2009 Value=0 (SD full or not ready).",
            dutch,
        )
    }
}
