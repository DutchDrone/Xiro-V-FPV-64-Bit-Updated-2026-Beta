package nl.xiro.xplorerv.diag

object DiagnosticFieldFallback {
    private val sdp = Regex("""SDP b=AS=(\d+)""")
    private val fps = Regex("""\bfps=([0-9]+(?:\.[0-9]+)?)""")

    fun sdpAsKbps(linkEvents: String): Int? {
        return sdp.findAll(linkEvents).mapNotNull { it.groupValues[1].toIntOrNull() }.lastOrNull()
            ?.takeIf { it > 0 }
    }

    fun measuredFps(linkEvents: String): Float? {
        return fps.findAll(linkEvents).mapNotNull { it.groupValues[1].toFloatOrNull() }.lastOrNull()
            ?.takeIf { it > 0f }
    }
}
