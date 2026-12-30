package nl.xiro.xplorerv.net

import okhttp3.Request
import java.io.InputStream

data class HttpProbeResult(
    val url: String,
    val success: Boolean,
    val code: Int?,
    val body: String?,
    val contentType: String?,
    val latencyMs: Long,
    val error: String?,
)

class DroneHttpClient(
    private val networkManager: DroneNetworkManager,
    private val gate: CameraHttpGate = CameraHttpGate(),
) {
    private val pool = SharedHttpPool(
        socketFactory = { networkManager.socketFactory() },
        lookup = { host -> networkManager.lookup(host).toList() },
        epoch = { networkManager.networkEpoch },
    )

    val cameraMaxRequestsPerHost: Int get() = pool.maxRequestsPerHost
    val cameraMaxRequests: Int get() = pool.maxRequests
    val sharedPool: SharedHttpPool get() = pool

    fun get(url: String, timeoutMs: Int, maxBodyChars: Int = 8000): HttpProbeResult {
        return gate.serialized { executeGet(url, timeoutMs, maxBodyChars) }
    }

    fun getFileList(url: String, timeoutMs: Int): Pair<HttpProbeResult, NovatekFileListParser.Result?> {
        return gate.serialized { executeFileList(url, timeoutMs) }
    }

    fun downloadBytes(url: String, timeoutMs: Int, maxBytes: Int = 512_000): Pair<ByteArray?, String?> {
        return gate.serialized { executeDownloadBytes(url, timeoutMs, maxBytes) }
    }

    fun openDownload(
        url: String,
        timeoutMs: Int,
        rangeStart: Long = 0L,
        onCall: (okhttp3.Call) -> Unit = {},
    ): DownloadHttpSession {
        val client = pool.client(timeoutMs, download = true)
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", RtspDiagnostics.USER_AGENT)
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
            .header("Connection", "keep-alive")
            .get()
        if (rangeStart > 0L) {
            builder.header("Range", "bytes=$rangeStart-")
        }
        val call = client.newCall(builder.build())
        onCall(call)
        return DownloadHttpSession(call, call.execute())
    }

    fun downloadStream(
        url: String,
        timeoutMs: Int,
        bufferSize: Int = 256 * 1024,
        cancelled: () -> Boolean = { false },
        onCall: (okhttp3.Call) -> Unit = {},
        onProgress: (read: Long, total: Long?) -> Unit = { _, _ -> },
        sink: java.io.OutputStream,
        rangeStart: Long = 0L,
    ): String? {
        return try {
            openDownload(url, timeoutMs, rangeStart, onCall).use { session ->
                if (session.code == 416) {
                    return "HTTP 416"
                }
                if (session.code !in 200..299) {
                    return "HTTP ${session.code}"
                }
                val input = session.stream ?: return nl.xiro.xplorerv.data.UiCopy.t("Lege download-response", "Empty download response")
                val total = session.contentLength
                val buf = ByteArray(bufferSize.coerceIn(128 * 1024, 256 * 1024))
                var readTotal = 0L
                while (true) {
                    if (cancelled() || session.call.isCanceled()) {
                        return nl.xiro.xplorerv.data.UiCopy.t("Download geannuleerd", "Download cancelled")
                    }
                    val n = input.read(buf)
                    if (n < 0) break
                    sink.write(buf, 0, n)
                    readTotal += n
                    onProgress(readTotal, total)
                }
                sink.flush()
                null
            }
        } catch (e: Exception) {
            if (cancelled()) nl.xiro.xplorerv.data.UiCopy.t("Download geannuleerd", "Download cancelled")
            else e.javaClass.simpleName + ": " + (e.message ?: nl.xiro.xplorerv.data.UiCopy.t("downloadfout", "download error"))
        }
    }

    private fun executeGet(url: String, timeoutMs: Int, maxBodyChars: Int): HttpProbeResult {
        val started = System.nanoTime()
        val client = pool.client(timeoutMs)
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", RtspDiagnostics.USER_AGENT)
                .header("Accept", "*/*")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val latency = elapsedMs(started)
                val raw = readLimitedText(response.body, MAX_HTTP_BYTES)
                HttpProbeResult(
                    url = url,
                    success = response.isSuccessful,
                    code = response.code,
                    body = truncate(raw, maxBodyChars),
                    contentType = response.header("Content-Type"),
                    latencyMs = latency,
                    error = null,
                )
            }
        } catch (e: Exception) {
            HttpProbeResult(
                url = url,
                success = false,
                code = null,
                body = null,
                contentType = null,
                latencyMs = elapsedMs(started),
                error = e.javaClass.simpleName + ": " + (e.message ?: nl.xiro.xplorerv.data.UiCopy.t("onbekende fout", "unknown error")),
            )
        }
    }

    private fun executeFileList(url: String, timeoutMs: Int): Pair<HttpProbeResult, NovatekFileListParser.Result?> {
        val started = System.nanoTime()
        val client = pool.client(timeoutMs.coerceAtLeast(8_000))
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", RtspDiagnostics.USER_AGENT)
                .header("Accept", "*/*")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val latency = elapsedMs(started)
                val stream: InputStream? = response.body?.byteStream()
                val capturing = stream?.let { CappedCaptureInputStream(it, RAW_LIST_CAP_BYTES) }
                val parsed = capturing?.let { NovatekFileListParser.parse(it) }
                val raw = capturing?.capturedText().orEmpty()
                val truncated = parsed != null && !parsed.wellFormed
                HttpProbeResult(
                    url = url,
                    success = response.isSuccessful && parsed?.error == null && parsed?.wellFormed == true,
                    code = response.code,
                    body = raw.ifBlank { null },
                    contentType = response.header("Content-Type"),
                    latencyMs = latency,
                    error = parsed?.error ?: if (truncated) "truncated LIST" else null,
                ) to parsed
            }
        } catch (e: Exception) {
            HttpProbeResult(
                url = url,
                success = false,
                code = null,
                body = null,
                contentType = null,
                latencyMs = elapsedMs(started),
                error = e.javaClass.simpleName + ": " + (e.message ?: nl.xiro.xplorerv.data.UiCopy.t("onbekende fout", "unknown error")),
            ) to null
        }
    }

    private fun executeDownloadBytes(url: String, timeoutMs: Int, maxBytes: Int): Pair<ByteArray?, String?> {
        val client = pool.client(timeoutMs.coerceAtLeast(8000))
        return try {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    null to "HTTP ${response.code}"
                } else {
                    val bytes = readLimitedBytes(response.body, minOf(maxBytes, MAX_HTTP_BYTES))
                    if (bytes.size > maxBytes) {
                        null to nl.xiro.xplorerv.data.UiCopy.t(
                            "Antwoord te groot voor preview (${bytes.size} bytes)",
                            "Response too large for preview (${bytes.size} bytes)",
                        )
                    } else {
                        bytes to null
                    }
                }
            }
        } catch (e: Exception) {
            null to (e.javaClass.simpleName + ": " + (e.message ?: nl.xiro.xplorerv.data.UiCopy.t("downloadfout", "download error")))
        }
    }

    private fun elapsedMs(started: Long): Long = (System.nanoTime() - started) / 1_000_000

    companion object {
        const val MAX_HTTP_BYTES = 4 * 1024 * 1024
        const val RAW_LIST_CAP_BYTES = 64 * 1024

        fun readLimitedText(body: okhttp3.ResponseBody?, maxBytes: Int = MAX_HTTP_BYTES): String {
            return readLimitedBytes(body, maxBytes).toString(Charsets.UTF_8)
        }

        fun readLimitedBytes(body: okhttp3.ResponseBody?, maxBytes: Int = MAX_HTTP_BYTES): ByteArray {
            if (body == null) return ByteArray(0)
            val declared = body.contentLength()
            if (declared > maxBytes) {
                throw java.io.IOException("HTTP body exceeds $maxBytes bytes")
            }
            body.byteStream().use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) {
                        throw java.io.IOException("HTTP body exceeds $maxBytes bytes")
                    }
                    out.write(buf, 0, n)
                }
                return out.toByteArray()
            }
        }
    }

    private fun truncate(text: String, max: Int): String {
        if (text.length <= max) return text
        return text.take(max) + "\n… [" + nl.xiro.xplorerv.data.UiCopy.t(
            "afgekapt, ${text.length} tekens totaal",
            "truncated, ${text.length} characters total",
        ) + "]"
    }
}

internal class CappedCaptureInputStream(
    inner: InputStream,
    private val cap: Int,
) : java.io.FilterInputStream(inner) {
    private val captured = java.io.ByteArrayOutputStream(minOf(cap, 8 * 1024))

    override fun read(): Int {
        val value = super.read()
        if (value >= 0 && captured.size() < cap) captured.write(value)
        return value
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val n = super.read(b, off, len)
        if (n > 0 && captured.size() < cap) {
            val room = cap - captured.size()
            captured.write(b, off, minOf(n, room))
        }
        return n
    }

    fun capturedText(): String = captured.toString(Charsets.UTF_8.name())
}
