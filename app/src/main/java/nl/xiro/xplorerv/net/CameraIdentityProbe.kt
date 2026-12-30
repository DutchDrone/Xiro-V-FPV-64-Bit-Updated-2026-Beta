package nl.xiro.xplorerv.net

import java.net.HttpURLConnection
import java.net.URL

data class IdentityHttpResult(
    val code: Int?,
    val body: String?,
    val redirected: Boolean = false,
)

/**
 * Bound, read-only cmd=3012 probe. Never follows redirects and never sends
 * any other camera command.
 */
object CameraIdentityProbe {
    const val TIMEOUT_MS = 1_200

    fun probe(
        cameraIp: String,
        timeoutMs: Int = TIMEOUT_MS,
        open: (URL) -> HttpURLConnection = { url -> url.openConnection() as HttpURLConnection },
    ): Boolean {
        val result = fetch(cameraIp, timeoutMs, open)
        if (result.redirected) return false
        return NovatekIdentity.isGenuineResponse(result.code, result.body)
    }

    fun fetch(
        cameraIp: String,
        timeoutMs: Int = TIMEOUT_MS,
        open: (URL) -> HttpURLConnection = { url -> url.openConnection() as HttpURLConnection },
    ): IdentityHttpResult {
        val url = URL(NovatekIdentity.identityUrl(cameraIp))
        var connection: HttpURLConnection? = null
        return try {
            connection = open(url)
            connection.instanceFollowRedirects = false
            connection.connectTimeout = timeoutMs.coerceAtLeast(200)
            connection.readTimeout = timeoutMs.coerceAtLeast(200)
            connection.requestMethod = "GET"
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", RtspDiagnostics.USER_AGENT)
            connection.setRequestProperty("Accept", "*/*")
            connection.setRequestProperty("Connection", "close")
            val code = connection.responseCode
            if (code in 300..399) {
                return IdentityHttpResult(code, null, redirected = true)
            }
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val buf = CharArray(NovatekIdentity.MAX_BODY_CHARS + 1)
                val read = reader.read(buf)
                if (read <= 0) "" else String(buf, 0, read)
            }
            IdentityHttpResult(code, body, redirected = false)
        } catch (error: Exception) {
            if (!IdentityProbeClassifier.isGenuineNetworkFailure(error)) {
                throw error
            }
            IdentityHttpResult(null, null, redirected = false)
        } finally {
            connection?.disconnect()
        }
    }
}
