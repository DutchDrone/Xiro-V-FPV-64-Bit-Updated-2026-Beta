package nl.xiro.xplorerv.media

import androidx.test.core.app.ApplicationProvider
import nl.xiro.xplorerv.XiroApp
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class SdDownloadStreamRobolectricTest {
    @Test
    fun partialContentResumeAppendsCleanlyAndMatchesSha256() {
        val payload = payload(96 * 1024)
        val dropAfter = 40 * 1024
        val ranges = CopyOnWriteArrayList<String?>()
        val encodings = CopyOnWriteArrayList<String?>()
        val requests = AtomicInteger(0)
        val server = TinyHttpServer { request ->
            encodings += request.header("Accept-Encoding")
            ranges += request.header("Range")
            val n = requests.incrementAndGet()
            if (n == 1) {
                TinyResponse(200, payload, dropAfterBytes = dropAfter)
            } else {
                val offset = parseRangeStart(request.header("Range"))
                TinyResponse(
                    code = 206,
                    body = payload.copyOfRange(offset, payload.size),
                    contentRange = "bytes $offset-${payload.size - 1}/${payload.size}",
                )
            }
        }
        val env = TestEnv(server)
        try {
            val outcome = env.download(payload.size.toLong())
            assertTrue(outcome.error ?: "ok", outcome.success)
            assertArrayEquals(sha256(payload), sha256(env.savedBytes("CLIP.MOV")))
            assertEquals(payload.size.toLong(), env.savedFile("CLIP.MOV").length())
            assertFalse(env.partExists())
            assertTrue(encodings.all { it.equals("identity", ignoreCase = true) })
            assertTrue(ranges.drop(1).any { it != null && it.startsWith("bytes=") && it != "bytes=0-" })
        } finally {
            env.close()
        }
    }

    @Test
    fun http200IgnoringRangeTruncatesAndRestartsWithoutDoubleLength() {
        val payload = payload(80 * 1024)
        val dropAfter = 24 * 1024
        val ranges = CopyOnWriteArrayList<String?>()
        val requests = AtomicInteger(0)
        val server = TinyHttpServer { request ->
            ranges += request.header("Range")
            val n = requests.incrementAndGet()
            if (n == 1) {
                TinyResponse(200, payload, dropAfterBytes = dropAfter)
            } else {
                TinyResponse(200, payload)
            }
        }
        val env = TestEnv(server)
        try {
            val outcome = env.download(payload.size.toLong(), dutchNotes = true)
            assertTrue(outcome.error ?: "ok", outcome.success)
            assertTrue(outcome.restartedWithoutRange)
            assertEquals("Camera ondersteunt geen hervatten — opnieuw gestart", outcome.note)
            val saved = env.savedBytes("CLIP.MOV")
            assertEquals(payload.size, saved.size)
            assertArrayEquals(sha256(payload), sha256(saved))
            assertFalse(env.partExists())
            assertTrue(ranges.any { it != null && it.startsWith("bytes=") })
        } finally {
            env.close()
        }
    }

    @Test
    fun explicitCancelDeletesPartAndSidecarWhileNetworkDropKeepsThem() {
        val payload = payload(72 * 1024)
        val cancel = AtomicBoolean(false)
        val cancelServer = TinyHttpServer {
            TinyResponse(200, payload, chunkDelayMs = 20, cancel = cancel)
        }
        val cancelEnv = TestEnv(cancelServer)
        try {
            val outcome = cancelEnv.engine.download(
                request = cancelEnv.request(payload.size.toLong()),
                timeoutMs = 8_000,
                userCancelled = { cancel.get() },
                onProgress = { read, _ ->
                    if (read > 16_000) cancel.set(true)
                },
            )
            assertTrue(outcome.cancelled)
            assertFalse(cancelEnv.partExists())
            assertFalse(cancelEnv.sidecarExists())
            assertFalse(cancelEnv.savedFile("CLIP.MOV").exists())
        } finally {
            cancelEnv.close()
        }

        val dropServer = TinyHttpServer {
            TinyResponse(200, payload, dropAfterBytes = 20 * 1024)
        }
        val dropEnv = TestEnv(dropServer)
        try {
            val outcome = dropEnv.download(payload.size.toLong())
            assertFalse(outcome.success)
            assertTrue(outcome.interrupted)
            assertTrue(dropEnv.partExists())
            assertTrue(dropEnv.sidecarExists())
            assertTrue(dropEnv.store.partSize(dropEnv.key()) > 0L)
            assertFalse(dropEnv.savedFile("CLIP.MOV").exists())
            val paused = dropEnv.store.listPaused()
            assertEquals(1, paused.size)
            assertTrue(paused.first().partBytes > 0L)
        } finally {
            dropEnv.close()
        }
    }

    @Test
    fun missingValidatorsRestartFromZeroInsteadOfAppending() {
        val payload = payload(64 * 1024)
        val dropAfter = 16 * 1024
        val requests = AtomicInteger(0)
        val server = TinyHttpServer { request ->
            val n = requests.incrementAndGet()
            if (n == 1) {
                TinyResponse(200, payload, dropAfterBytes = dropAfter, etag = null, lastModified = null)
            } else if (request.header("Range") != null) {
                val offset = parseRangeStart(request.header("Range"))
                TinyResponse(
                    code = 206,
                    body = payload.copyOfRange(offset, payload.size),
                    contentRange = "bytes $offset-${payload.size - 1}/${payload.size}",
                    etag = null,
                    lastModified = null,
                )
            } else {
                TinyResponse(200, payload, etag = null, lastModified = null)
            }
        }
        val env = TestEnv(server)
        try {
            val outcome = env.download(payload.size.toLong())
            assertTrue(outcome.error ?: "ok", outcome.success)
            assertTrue(outcome.restartedWithoutRange)
            assertArrayEquals(payload, env.savedBytes("CLIP.MOV"))
        } finally {
            env.close()
        }
    }

    @Test
    fun http416OnCompletePartPublishesAndIncompleteRestarts() {
        val payload = payload(32 * 1024)
        val completeServer = TinyHttpServer {
            TinyResponse(416, ByteArray(0), etag = "\"clip-v1\"", lastModified = "Fri, 25 Dec 2026 08:00:00 GMT")
        }
        val completeEnv = TestEnv(completeServer)
        try {
            val key = completeEnv.key()
            completeEnv.store.partFile(key).parentFile?.mkdirs()
            completeEnv.store.partFile(key).writeBytes(payload)
            completeEnv.store.writeSidecar(
                key,
                nl.xiro.xplorerv.media.SdDownloadSidecar(
                    url = completeEnv.url,
                    remoteFilename = "CLIP.MOV",
                    expectedSize = payload.size.toLong(),
                    mimeType = "video/quicktime",
                    bytesDownloaded = payload.size.toLong(),
                    etag = "\"clip-v1\"",
                    lastModified = "Fri, 25 Dec 2026 08:00:00 GMT",
                ),
            )
            val outcome = completeEnv.download(payload.size.toLong())
            assertTrue(outcome.error ?: "ok", outcome.success)
            assertArrayEquals(payload, completeEnv.savedBytes("CLIP.MOV"))
        } finally {
            completeEnv.close()
        }

        val requests = AtomicInteger(0)
        val restartServer = TinyHttpServer { request ->
            val n = requests.incrementAndGet()
            if (n == 1) {
                TinyResponse(416, ByteArray(0))
            } else {
                TinyResponse(200, payload)
            }
        }
        val restartEnv = TestEnv(restartServer)
        try {
            val key = restartEnv.key()
            restartEnv.store.partFile(key).parentFile?.mkdirs()
            restartEnv.store.partFile(key).writeBytes(payload.copyOf(8 * 1024))
            val outcome = restartEnv.download(payload.size.toLong())
            assertTrue(outcome.error ?: "ok", outcome.success)
            assertTrue(outcome.restartedWithoutRange)
            assertArrayEquals(payload, restartEnv.savedBytes("CLIP.MOV"))
        } finally {
            restartEnv.close()
        }
    }

    @Test
    fun transientHttp503KeepsPartialFileForResume() {
        val payload = payload(40 * 1024)
        val requests = AtomicInteger(0)
        val server = TinyHttpServer {
            val n = requests.incrementAndGet()
            if (n == 1) {
                TinyResponse(200, payload, dropAfterBytes = 12 * 1024)
            } else {
                TinyResponse(503, "busy".toByteArray())
            }
        }
        val env = TestEnv(server)
        try {
            val outcome = env.download(payload.size.toLong())
            assertFalse(outcome.success)
            assertTrue(env.partExists())
            assertTrue(env.store.partSize(env.key()) > 0L)
            assertFalse(env.savedFile("CLIP.MOV").exists())
        } finally {
            env.close()
        }
    }

    @Test
    fun downloadSendsIdentityEncodingAndRangeAfterPartialBytes() {
        val payload = payload(48 * 1024)
        val encodings = CopyOnWriteArrayList<String?>()
        val ranges = CopyOnWriteArrayList<String?>()
        val requests = AtomicInteger(0)
        val server = TinyHttpServer { request ->
            encodings += request.header("Accept-Encoding")
            ranges += request.header("Range")
            val n = requests.incrementAndGet()
            if (n == 1) {
                TinyResponse(200, payload, dropAfterBytes = 12 * 1024)
            } else {
                val offset = parseRangeStart(request.header("Range"))
                TinyResponse(
                    code = 206,
                    body = payload.copyOfRange(offset, payload.size),
                    contentRange = "bytes $offset-${payload.size - 1}/${payload.size}",
                )
            }
        }
        val env = TestEnv(server)
        try {
            val outcome = env.download(payload.size.toLong())
            assertTrue(outcome.error ?: "ok", outcome.success)
            assertTrue(encodings.isNotEmpty())
            assertTrue(encodings.all { it.equals("identity", ignoreCase = true) })
            assertEquals(null, ranges.first())
            assertNotNull(ranges.drop(1).firstOrNull { it != null && it.startsWith("bytes=") })
            assertArrayEquals(payload, env.savedBytes("CLIP.MOV"))
        } finally {
            env.close()
        }
    }

    private fun payload(size: Int): ByteArray = ByteArray(size) { index -> (index % 251).toByte() }

    private fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun parseRangeStart(range: String?): Int {
        if (range.isNullOrBlank()) return 0
        return range.removePrefix("bytes=").substringBefore("-").toIntOrNull() ?: 0
    }

    private inner class TestEnv(server: TinyHttpServer) {
        val app: XiroApp = ApplicationProvider.getApplicationContext()
        val dir = File(app.cacheDir, "sd-dl-${System.nanoTime()}").apply { mkdirs() }
        val store = SdDownloadStore(File(dir, "downloads"))
        val sinkDir = File(dir, "gallery").apply { mkdirs() }
        val engine = SdDownloadEngine(
            store = store,
            http = app.httpClient,
            sink = FileMediaSink(sinkDir),
            sleeper = {},
        )
        val url: String
        private val http = server.also { it.start() }

        init {
            url = "http://127.0.0.1:${http.port}/DCIM/MOVIE/CLIP.MOV"
        }

        fun request(expected: Long) = SdDownloadRequest(
            url = url,
            remoteFilename = "CLIP.MOV",
            expectedSize = expected,
            mimeType = "video/quicktime",
        )

        fun key() = store.keyFor(url, "CLIP.MOV")

        fun download(expected: Long, dutchNotes: Boolean = true) = engine.download(
            request = request(expected),
            timeoutMs = 8_000,
            userCancelled = { false },
            dutchNotes = dutchNotes,
        )

        fun partExists() = store.partFile(key()).isFile
        fun sidecarExists() = store.sidecarFile(key()).isFile
        fun savedFile(name: String) = File(sinkDir, name)
        fun savedBytes(name: String) = savedFile(name).readBytes()

        fun close() {
            http.stop()
            dir.deleteRecursively()
        }
    }
}

private data class TinyRequest(val headers: Map<String, String>) {
    fun header(name: String): String? = headers.entries.firstOrNull { it.key.equals(name, true) }?.value
}

private data class TinyResponse(
    val code: Int,
    val body: ByteArray,
    val contentRange: String? = null,
    val dropAfterBytes: Int? = null,
    val chunkDelayMs: Long = 0L,
    val cancel: AtomicBoolean? = null,
    val etag: String? = "\"clip-v1\"",
    val lastModified: String? = "Fri, 25 Dec 2026 08:00:00 GMT",
)

private class TinyHttpServer(private val handler: (TinyRequest) -> TinyResponse) {
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val executor = Executors.newCachedThreadPool()
    val port: Int = server.localPort

    fun start() {
        executor.execute {
            while (!server.isClosed) {
                val socket = try {
                    server.accept()
                } catch (_: Exception) {
                    break
                }
                executor.execute { serve(socket) }
            }
        }
    }

    fun stop() {
        runCatching { server.close() }
        executor.shutdownNow()
    }

    private fun serve(socket: Socket) {
        socket.use { client ->
            val reader = BufferedReader(InputStreamReader(client.getInputStream()))
            val requestLine = reader.readLine() ?: return
            if (!requestLine.startsWith("GET ")) return
            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                val idx = line.indexOf(':')
                if (idx > 0) headers[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
            }
            val response = handler(TinyRequest(headers))
            val out = client.getOutputStream()
            val reason = when (response.code) {
                206 -> "Partial Content"
                416 -> "Range Not Satisfiable"
                503 -> "Service Unavailable"
                else -> "OK"
            }
            val declared = response.body.size
            val header = buildString {
                append("HTTP/1.1 ${response.code} $reason\r\n")
                append("Content-Type: video/quicktime\r\n")
                append("Content-Length: $declared\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Connection: close\r\n")
                if (response.contentRange != null) append("Content-Range: ${response.contentRange}\r\n")
                if (!response.etag.isNullOrBlank()) append("ETag: ${response.etag}\r\n")
                if (!response.lastModified.isNullOrBlank()) append("Last-Modified: ${response.lastModified}\r\n")
                append("\r\n")
            }
            out.write(header.toByteArray())
            val limit = response.dropAfterBytes ?: response.body.size
            var offset = 0
            while (offset < limit && response.cancel?.get() != true) {
                val n = minOf(8 * 1024, limit - offset)
                out.write(response.body, offset, n)
                out.flush()
                offset += n
                if (response.chunkDelayMs > 0) Thread.sleep(response.chunkDelayMs)
            }
            if (response.dropAfterBytes != null) {
                client.close()
            }
        }
    }
}
