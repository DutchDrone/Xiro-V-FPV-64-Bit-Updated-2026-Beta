package nl.xiro.xplorerv.data

object StatusCopy {
    fun display(status: String, dutch: Boolean = UiLanguage.dutch): String {
        if (dutch) return status
        return when {
            status == "gepauzeerd" -> "paused"
            status == "binden…" -> "binding…"
            status == "gestopt" -> "stopped"
            status == "geen signaal / stale" -> "no signal / stale"
            status == "gebonden, alleen ontvangen" -> "bound, receive only"
            status == "live" -> "live"
            status == "verbonden, alleen lezen" -> "connected, read only"
            status == "peer sloot, opnieuw verbinden" -> "peer closed, reconnecting"
            status == "peer sloot verbinding" -> "peer closed the connection"
            status == "wachten…" -> "waiting…"
            status == "niet gestart" -> "not started"
            status == "verbinden…" -> "connecting…"
            status.startsWith("fout:") -> "error:" + status.removePrefix("fout:")
            status.startsWith("framefout:") -> "frame error:" + status.removePrefix("framefout:")
            status == "fout: listener herstart" -> "error: listener restart"
            status == "fout: vorige worker nog actief" -> "error: previous worker still active"
            else -> status
        }
    }
}
