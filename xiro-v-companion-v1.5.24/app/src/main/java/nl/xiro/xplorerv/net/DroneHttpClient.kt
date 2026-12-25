package nl.xiro.xplorerv.net

import okhttp3.Request
import okhttp3.ResponseBody
import java.io.ByteArrayOutputStream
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
                if (session.code !in 200..299) {
                    return "HTTP ${session.code}"
                }
                val input = session.stream ?: return "Lege download-response"
                val total = session.contentLength
                val buf = ByteArray(bufferSize.coerceIn(128 * 1024, 256 * 1024))
                var readTotal = 0L
                while (true) {
                    if (cancelled() || session.call.isCanceled()) return "Download geannuleerd"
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
            if (cancelled()) "Download geannuleerd"
            else e.javaClass.simpleName + ": " + (e.message ?: "downloadfout")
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
                val raw = readLimitedText(response.body, maxBodyChars)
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
                error = e.javaClass.simpleName + ": " + (e.message ?: "onbekende fout"),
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
                val parsed = stream?.let { NovatekFileListParser.parse(it) }
                val summary = buildString {
                    append("cmd=3015 streaming parse files=")
                    append(parsed?.files?.size ?: 0)
                    parsed?.status?.let { append(" Status=").append(it) }
                    parsed?.error?.let { append(" error=").append(it) }
                }
                val truncated = parsed != null && !parsed.wellFormed
                HttpProbeResult(
                    url = url,
                    success = response.isSuccessful && parsed?.error == null && parsed?.wellFormed == true,
                    code = response.code,
                    body = summary,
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
                error = e.javaClass.simpleName + ": " + (e.message ?: "onbekende fout"),
            ) to null
        }
    }

    private fun executeDownloadBytes(url: String, timeoutMs: Int, maxBytes: Int): Pair<ByteArray?, String?> {
        val client = pool.client(timeoutMs.coerceAtLeast(8000))
        val safeMaxBytes = maxBytes.coerceIn(0, 4_194_304)
        return try {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    null to "HTTP ${response.code}"
                } else {
                    val bytes = readLimitedBytes(response.body, safeMaxBytes + 1)
                    if (bytes.size > safeMaxBytes) {
                        null to "Antwoord te groot voor preview (${bytes.size} bytes)"
                    } else {
                        bytes to null
                    }
                }
            }
        } catch (e: Exception) {
            null to (e.javaClass.simpleName + ": " + (e.message ?: "downloadfout"))
        }
    }

    private fun elapsedMs(started: Long): Long = (System.nanoTime() - started) / 1_000_000

    private fun truncate(text: String, max: Int): String {
        if (text.length <= max) return text
        return text.take(max) + "\n… [afgekapt, ${text.length} tekens totaal]"
    }

    private fun readLimitedText(body: ResponseBody?, maxChars: Int): String {
        val limit = maxChars.coerceIn(0, 1_048_576)
        val rawBytes = readLimitedBytes(body, (limit.toLong() * 4).coerceAtMost(4_194_304L).toInt())
        val raw = rawBytes.toString(Charsets.UTF_8)
        return truncate(raw, limit)
    }

    private fun readLimitedBytes(body: ResponseBody?, maxBytes: Int): ByteArray {
        val bodyBytes = body ?: return ByteArray(0)
        val limit = maxBytes.coerceIn(0, 4_194_305)
        val source = bodyBytes.source()
        val output = ByteArrayOutputStream(minOf(limit, 8192).coerceAtLeast(1))
        val buffer = ByteArray(8192)
        var remaining = limit
        while (remaining > 0) {
            val read = source.read(buffer, 0, minOf(buffer.size, remaining))
            if (read < 0) break
            if (read == 0) continue
            output.write(buffer, 0, read)
            remaining -= read
        }
        return output.toByteArray()
    }
}
