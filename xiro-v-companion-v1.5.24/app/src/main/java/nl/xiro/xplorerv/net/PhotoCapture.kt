package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.UiCopy

/**
 * Photo command policy. Idle Fly/Camera uses cmd=1001. Recording uses cmd=2017
 * when the camera lists it. Failures always keep HTTP code, Novatek Status,
 * timeout, network-gate, or busy/recording text. Missing Status is not success.
 */
object PhotoCapture {
    const val TIMEOUT_MS = 8_000

    fun command(recording: Boolean, transitioning: Boolean): Int {
        return if (recording && !transitioning) NovatekCommands.PHOTO_IN_MOVIE else NovatekCommands.TAKE_PHOTO
    }

    fun timeoutMs(requestTimeoutMs: Int): Int = maxOf(requestTimeoutMs, TIMEOUT_MS)

    fun shouldFallbackTo2017(
        attemptedCmd: Int,
        recording: Boolean,
        supported: Set<Int>?,
        failed: Boolean,
    ): Boolean {
        if (!failed || attemptedCmd != NovatekCommands.TAKE_PHOTO) return false
        if (!recording) return false
        return supported == null || NovatekCommands.PHOTO_IN_MOVIE in supported
    }

    fun resultMessage(
        cmd: Int,
        result: HttpProbeResult,
        status: String?,
        dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch,
    ): String {
        val http = result.code?.toString() ?: "—"
        val novatek = status ?: "—"
        val error = result.error
        return when {
            error != null && (
                error.contains("drone Wi-Fi not confirmed", ignoreCase = true) ||
                    error.contains("drone-Wi-Fi niet bevestigd", ignoreCase = true)
                ) ->
                UiCopy.t(
                    "Foto cmd=$cmd mislukt: drone-Wi-Fi niet bevestigd. HTTP $http. $error",
                    "Photo cmd=$cmd failed: drone Wi-Fi not confirmed. HTTP $http. $error",
                    dutch,
                )
            error != null && (
                error.contains("timeout", ignoreCase = true) ||
                    error.contains("timed out", ignoreCase = true)
                ) ->
                UiCopy.t(
                    "Foto cmd=$cmd time-out na ${result.latencyMs} ms. HTTP $http. $error",
                    "Photo cmd=$cmd timed out after ${result.latencyMs} ms. HTTP $http. $error",
                    dutch,
                )
            error != null ->
                UiCopy.t(
                    "Foto cmd=$cmd mislukt: $error. HTTP $http.",
                    "Photo cmd=$cmd failed: $error. HTTP $http.",
                    dutch,
                )
            status?.toIntOrNull()?.let { it < 0 } == true -> {
                val named = NovatekStatusNames.format(status, dutch)
                val hint = NovatekStatusNames.photoHint(status, dutch)
                UiCopy.t(
                    "Foto cmd=$cmd geweigerd: HTTP $http, Novatek $named. Geen succes aangenomen." +
                        (hint?.let { " $it" } ?: ""),
                    "Photo cmd=$cmd rejected: HTTP $http, Novatek $named. Success is not assumed." +
                        (hint?.let { " $it" } ?: ""),
                    dutch,
                )
            }
            result.code != null && result.code !in 200..299 ->
                UiCopy.t(
                    "Foto cmd=$cmd HTTP $http, Status=$novatek.",
                    "Photo cmd=$cmd HTTP $http, Status=$novatek.",
                    dutch,
                )
            status.isNullOrBlank() ->
                UiCopy.t(
                    "Foto cmd=$cmd: HTTP $http, geen Novatek Status in XML. Geen succes aangenomen.",
                    "Photo cmd=$cmd: HTTP $http, no Novatek Status in XML. Success is not assumed.",
                    dutch,
                )
            else ->
                UiCopy.t(
                    "Foto cmd=$cmd OK: HTTP $http, Status=$novatek.",
                    "Photo cmd=$cmd OK: HTTP $http, Status=$novatek.",
                    dutch,
                )
        }
    }

    fun succeeded(result: HttpProbeResult, status: String?): Boolean {
        if (result.error != null) return false
        if (result.code != null && result.code !in 200..299) return false
        val code = status?.toIntOrNull() ?: return false
        return code >= 0
    }
}
