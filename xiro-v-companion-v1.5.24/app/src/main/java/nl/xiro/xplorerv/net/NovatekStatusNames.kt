package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.UiCopy

/**
 * Human-readable Novatek Wi-Fi status names. Unknown codes stay numeric.
 */
object NovatekStatusNames {
    fun name(status: Int): String? = when (status) {
        -1 -> "WIFIAPP_RET_NOFILE"
        -2 -> "WIFIAPP_RET_EXIF_ERR"
        -3 -> "WIFIAPP_RET_NOBUF"
        -4 -> "WIFIAPP_RET_FILE_LOCKED"
        -5 -> "WIFIAPP_RET_FILE_ERROR"
        -11 -> "WIFIAPP_RET_STORAGE_FULL"
        -12 -> "WIFIAPP_RET_FOLDER_FULL"
        -13 -> "WIFIAPP_RET_FAIL"
        -21 -> "WIFIAPP_RET_PAR_ERR"
        -256 -> "WIFIAPP_RET_CMD_NOTFOUND"
        else -> null
    }

    fun format(status: String?, dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        val code = status?.toIntOrNull() ?: return status ?: "—"
        val named = name(code) ?: return "Status=$status"
        return "Status=$status $named"
    }

    fun photoHint(status: String?, dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String? {
        val code = status?.toIntOrNull() ?: return null
        return when (code) {
            -5 -> UiCopy.t(
                "WIFIAPP_RET_FILE_ERROR (-5). Controleer of de SD-kaart beschrijfbaar is. Formatteer niet met par=0. cmd=3001 blijft uit, tenzij je de experimentele schakelaar in Geavanceerd aanzet.",
                "WIFIAPP_RET_FILE_ERROR (-5). Check that the SD card is writable. Do not format with par=0. cmd=3001 stays off unless you enable the experimental switch in Advanced.",
                dutch,
            )
            -11 -> UiCopy.t(
                "WIFIAPP_RET_STORAGE_FULL (-11). SD-kaart is vol.",
                "WIFIAPP_RET_STORAGE_FULL (-11). The SD card is full.",
                dutch,
            )
            -12 -> UiCopy.t(
                "WIFIAPP_RET_FOLDER_FULL (-12). Fotomap is vol.",
                "WIFIAPP_RET_FOLDER_FULL (-12). The photo folder is full.",
                dutch,
            )
            -13 -> UiCopy.t(
                "WIFIAPP_RET_FAIL (-13). Commando mislukt; bij foto vaak verkeerde cameramodus.",
                "WIFIAPP_RET_FAIL (-13). Command failed; for photos this is often the wrong camera mode.",
                dutch,
            )
            else -> name(code)?.let { "$it ($code)" }
        }
    }
}
