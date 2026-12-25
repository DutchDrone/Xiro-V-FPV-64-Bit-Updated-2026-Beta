package nl.xiro.xplorerv.net

import java.io.BufferedInputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets

data class RtspHandshakeResult(
    val url: String,
    val options: RtspParsedResponse?,
    val describe: RtspParsedResponse?,
    val optionsLatencyMs: Long,
    val describeLatencyMs: Long?,
    val error: String?,
    val log: String,
    val responded: Boolean,
)

object RtspHandshake {
    fun probe(networkManager: DroneNetworkManager, rtspUrl: String, timeoutMs: Int): RtspHandshakeResult {
        val parts = RtspDiagnostics.parseUrl(rtspUrl)
        if (parts == null) {
            val log = t("Ongeldige RTSP-URL: $rtspUrl", "Invalid RTSP URL: $rtspUrl")
            return RtspHandshakeResult(rtspUrl, null, null, 0, null, log, log, false)
        }
        val socket = Socket()
        val started = System.nanoTime()
        return try {
            networkManager.bindSocket(socket)
            val address = networkManager.lookup(parts.host).firstOrNull()
                ?: return fail(rtspUrl, started, t("Host ${parts.host} kon niet worden opgezocht.", "Host ${parts.host} could not be resolved."))
            socket.connect(InetSocketAddress(address, parts.port), timeoutMs)
            socket.soTimeout = timeoutMs
            val output = socket.getOutputStream()
            val input = BufferedInputStream(socket.getInputStream())

            val optionsReq = RtspDiagnostics.buildRequest("OPTIONS", parts, 1)
            val optionsStarted = System.nanoTime()
            output.write(optionsReq.toByteArray(StandardCharsets.US_ASCII))
            output.flush()
            val optionsRaw = readRtspMessage(input, timeoutMs)
            val optionsLatency = elapsed(optionsStarted)
            val optionsParsed = RtspDiagnostics.parseResponse(optionsRaw)
            val optionsOk = optionsParsed.statusCode != null

            var describeParsed: RtspParsedResponse? = null
            var describeLatency: Long? = null
            if (optionsOk) {
                val describeReq = RtspDiagnostics.buildRequest(
                    "DESCRIBE",
                    parts,
                    2,
                    mapOf("Accept" to "application/sdp"),
                )
                val describeStarted = System.nanoTime()
                output.write(describeReq.toByteArray(StandardCharsets.US_ASCII))
                output.flush()
                val describeRaw = readRtspMessage(input, timeoutMs)
                describeLatency = elapsed(describeStarted)
                describeParsed = RtspDiagnostics.parseResponse(describeRaw)
            }

            val log = buildString {
                append(RtspDiagnostics.formatDiagnostic("OPTIONS", rtspUrl, optionsLatency, optionsParsed, null))
                append("\n\n")
                if (describeParsed != null) {
                    append(
                        RtspDiagnostics.formatDiagnostic(
                            "DESCRIBE",
                            rtspUrl,
                            describeLatency ?: 0,
                            describeParsed,
                            null,
                        ),
                    )
                } else {
                    append(t("DESCRIBE overgeslagen omdat OPTIONS geen RTSP-statusregel teruggaf.", "DESCRIBE skipped because OPTIONS returned no RTSP status line."))
                }
            }
            RtspHandshakeResult(
                url = rtspUrl,
                options = optionsParsed,
                describe = describeParsed,
                optionsLatencyMs = optionsLatency,
                describeLatencyMs = describeLatency,
                error = if (optionsOk) null else (optionsParsed.parseNote ?: t("OPTIONS gaf geen RTSP-status.", "OPTIONS returned no RTSP status.")),
                log = log,
                responded = optionsOk,
            )
        } catch (e: Exception) {
            fail(rtspUrl, started, e.javaClass.simpleName + ": " + (e.message ?: t("RTSP-handshake mislukt", "RTSP handshake failed")))
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun fail(url: String, started: Long, error: String): RtspHandshakeResult {
        val latency = elapsed(started)
        val log = RtspDiagnostics.formatDiagnostic("OPTIONS", url, latency, null, error)
        return RtspHandshakeResult(url, null, null, latency, null, error, log, false)
    }

    private fun readRtspMessage(input: BufferedInputStream, timeoutMs: Int): String {
        val buffer = ByteArrayOutput()
        val deadline = nl.xiro.xplorerv.time.Clocks.elapsedRealtime() + timeoutMs
        var headerEnded = false
        var contentLength = 0
        while (nl.xiro.xplorerv.time.Clocks.elapsedRealtime() < deadline) {
            val next = input.read()
            if (next < 0) break
            buffer.write(next)
            val text = buffer.asAscii()
            if (!headerEnded && (text.contains("\r\n\r\n") || text.contains("\n\n"))) {
                headerEnded = true
                val parsed = RtspDiagnostics.parseResponse(text)
                contentLength = parsed.headers.entries
                    .firstOrNull { it.key.equals("Content-Length", true) }
                    ?.value?.toIntOrNull() ?: 0
                if (contentLength <= 0) break
            }
            if (headerEnded && contentLength > 0) {
                val body = text.substringAfter("\r\n\r\n", text.substringAfter("\n\n", ""))
                if (body.toByteArray(StandardCharsets.ISO_8859_1).size >= contentLength) break
            }
            if (buffer.size > 64_000) break
        }
        return buffer.asAscii()
    }

    private fun elapsed(started: Long): Long = (System.nanoTime() - started) / 1_000_000

    private fun t(dutch: String, english: String): String =
        nl.xiro.xplorerv.data.UiCopy.t(dutch, english)

    private class ByteArrayOutput {
        private val data = ArrayList<Byte>(1024)
        val size: Int get() = data.size
        fun write(value: Int) {
            data.add(value.toByte())
        }
        fun asAscii(): String {
            val bytes = ByteArray(data.size) { data[it] }
            return String(bytes, StandardCharsets.ISO_8859_1)
        }
    }
}
