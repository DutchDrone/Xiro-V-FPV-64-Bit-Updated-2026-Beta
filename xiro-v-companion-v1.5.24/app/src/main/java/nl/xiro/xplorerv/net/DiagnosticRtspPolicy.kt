package nl.xiro.xplorerv.net

object DiagnosticRtspPolicy {
    const val DIAGNOSTIC_TIMEOUT_MS = 5_000

    fun shouldSkipProbe(fpvActive: Boolean, recording: Boolean, recordTransitioning: Boolean): Boolean {
        return fpvActive || recording || recordTransitioning
    }

    fun skipMessage(dutch: Boolean): String {
        return if (dutch) {
            "overgeslagen — live FPV of opname is actief op LIVE555"
        } else {
            "skipped — live FPV or recording is active on LIVE555"
        }
    }

    fun describeLayers(
        tcpReachable: Boolean,
        statusLine: String?,
        sdpUsable: Boolean,
        firstFrame: Boolean,
        dutch: Boolean,
    ): String {
        return buildString {
            appendLine("tcp554=${if (tcpReachable) "reachable" else "unreachable"}")
            appendLine("rtspStatus=${statusLine ?: "—"}")
            appendLine("sdpUsable=$sdpUsable")
            appendLine("videoFrames=$firstFrame")
            append(
                if (dutch) {
                    "Een RTSP-statusregel alleen is geen videobeeld."
                } else {
                    "An RTSP status line alone is not video."
                },
            )
        }
    }
}
