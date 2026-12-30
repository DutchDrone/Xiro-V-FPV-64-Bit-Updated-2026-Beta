package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.UiCopy

/**
 * Honest labels for cmd=3002 extras. par values stay firmware-dependent and unconfirmed.
 */
object CameraExtraFormat {
    fun digitalZoom(par: String?, dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        val value = par?.ifBlank { null } ?: "—"
        return UiCopy.t("Camera 2031 par=$value (niet bevestigd)", "Camera 2031 par=$value (unconfirmed)", dutch)
    }

    fun antiFlicker(par: String?, dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        val value = par?.ifBlank { null } ?: "—"
        val guess = when (par) {
            "0" -> UiCopy.t("50 Hz?", "50 Hz?", dutch)
            "1" -> UiCopy.t("60 Hz?", "60 Hz?", dutch)
            else -> UiCopy.t("onbekend", "unknown", dutch)
        }
        return UiCopy.t("Anti-flicker 3080=$value ($guess)", "Anti-flicker 3080=$value ($guess)", dutch)
    }

    fun photoInMovie(status: String?, dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        val code = status?.toIntOrNull()
        return when {
            code != null && code < 0 -> UiCopy.t(
                "Foto tijdens opname cmd=2017 geweigerd (Status=$status).",
                "Photo during recording cmd=2017 rejected (Status=$status).",
                dutch,
            )
            status != null -> UiCopy.t(
                "Foto tijdens opname cmd=2017 Status=$status.",
                "Photo during recording cmd=2017 Status=$status.",
                dutch,
            )
            else -> UiCopy.t("Foto tijdens opname cmd=2017: geen status.", "Photo during recording cmd=2017: no status.", dutch)
        }
    }

    fun proImage(cmd: Int, par: String?, dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        val name = NovatekCommands.label(cmd, dutch)
        val value = par?.ifBlank { null } ?: "—"
        return "$name · par=$value"
    }
}
