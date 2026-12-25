package nl.xiro.xplorerv.net

/**
 * cmd=2010 live-view size. 0 and 3 are confirmed on UG3300_C_FW_4.9.1_150827_H.
 * par=1 and par=2 stay unconfirmed.
 */
object LiveSizeMap {
    fun pixels(par: String?): String? = when (par) {
        "0" -> "1280×720"
        "3" -> "640×360"
        else -> null
    }

    fun label(par: String?, dutch: Boolean = false): String = when (par) {
        "0" -> if (dutch) "1280×720 (2010=0, bevestigd)" else "1280×720 (2010=0, confirmed)"
        "3" -> if (dutch) "640×360 (2010=3, bevestigd)" else "640×360 (2010=3, confirmed)"
        "1" -> if (dutch) "Live-view par=1 (nog te testen)" else "Live-view par=1 (unconfirmed)"
        "2" -> if (dutch) "Live-view par=2 (nog te testen)" else "Live-view par=2 (unconfirmed)"
        null, "" -> "—"
        else -> "par=$par"
    }
}
