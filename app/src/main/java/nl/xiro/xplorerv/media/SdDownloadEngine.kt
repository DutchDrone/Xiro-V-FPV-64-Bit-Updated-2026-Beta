package nl.xiro.xplorerv.media

import nl.xiro.xplorerv.net.DownloadHttpSession
import nl.xiro.xplorerv.net.DroneHttpClient
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.FileInputStream
import java.io.FileOutputStream

data class SdDownloadRequest(
    val url: String,
    val remoteFilename: String,
    val expectedSize: Long?,
    val mimeType: String,
)

data class SdDownloadOutcome(
    val success: Boolean,
    val cancelled: Boolean,
    val interrupted: Boolean,
    val restartedWithoutRange: Boolean,
    val bytes: Long,
    val expectedSize: Long?,
    val savedPath: String?,
    val error: String?,
    val note: String?,
    val key: String,
)

class SdDownloadEngine(
    private val store: SdDownloadStore,
    private val http: DroneHttpClient,
    private val sink: MediaSaveSink,
    private val sleeper: (Long) -> Unit = { Thread.sleep(it) },
) {
    fun download(
        request: SdDownloadRequest,
        timeoutMs: Int,
        userCancelled: () -> Boolean,
        interrupted: () -> Boolean = { false },
        onCall: (okhttp3.Call) -> Unit = {},
        onProgress: (read: Long, total: Long?) -> Unit = { _, _ -> },
        dutchNotes: Boolean = true,
    ): SdDownloadOutcome {
        val key = store.keyFor(request.url, request.remoteFilename)
        var restarted = false
        var note: String? = null
        var failures = 0
        persist(key, request)
        while (true) {
            if (userCancelled()) return cancel(key, request, restarted, note, dutchNotes)
            if (interrupted()) return pause(key, request, restarted, note, text(dutchNotes, "Download onderbroken", "Download interrupted"))
            val offset = store.partSize(key)
            try {
                http.openDownload(request.url, timeoutMs, rangeStart = offset, onCall = onCall).use { session ->
                    val stored = store.readSidecar(key)
                    val decision = DownloadResume.decide(
                        offset = offset,
                        code = session.code,
                        contentRange = session.contentRange,
                        stored = DownloadResume.Validators(stored?.etag, stored?.lastModified),
                        responseEtag = session.etag,
                        responseLastModified = session.lastModified,
                    )
                    if (decision == DownloadResume.Decision.TRANSIENT || session.code in 500..599) {
                        persist(key, request)
                        failures += 1
                        if (!retryWait(failures, userCancelled, interrupted)) {
                            return if (userCancelled()) cancel(key, request, restarted, note, dutchNotes)
                            else pause(key, request, restarted, note, "HTTP ${session.code}")
                        }
                        return@use
                    }
                    if (session.code == 416 || decision == DownloadResume.Decision.RANGE_NOT_SATISFIABLE) {
                        val size = store.partSize(key)
                        val sidecarSize = store.readSidecar(key)?.expectedSize
                        val rangeTotal = HttpRange.unsatisfiedTotal(session.contentRange)
                        val known = request.expectedSize ?: sidecarSize ?: rangeTotal
                        if (known != null && size == known) {
                            return publishIfComplete(key, request, known, restarted, note, dutchNotes)
                        }
                        store.truncatePart(key)
                        restarted = true
                        note = text(dutchNotes, "HTTP 416 — opnieuw gestart vanaf byte 0", "HTTP 416 — restarted from byte 0")
                        persist(key, request, session.etag, session.lastModified)
                        return@use
                    }
                    if (offset > 0L && decision == DownloadResume.Decision.RESTART) {
                        store.truncatePart(key)
                        restarted = true
                        note = if (session.code == 200) {
                            if (dutchNotes) {
                                "Camera ondersteunt geen hervatten — opnieuw gestart"
                            } else {
                                "Camera doesn't support resume — restarted"
                            }
                        } else if (dutchNotes) {
                            "Bestand gewijzigd of server gaf geen 206 — opnieuw gestart vanaf byte 0"
                        } else {
                            "File changed or server did not return 206 — restarted from byte 0"
                        }
                        persist(key, request, session.etag, session.lastModified)
                        return@use
                    }
                    if (offset > 0L && decision == DownloadResume.Decision.REJECT_RANGE) {
                        store.truncatePart(key)
                        failures += 1
                        if (!retryWait(failures, userCancelled, interrupted)) {
                            return if (userCancelled()) cancel(key, request, restarted, note, dutchNotes)
                            else pause(key, request, restarted, note, text(dutchNotes, "Ongeldige Content-Range", "Invalid Content-Range"))
                        }
                        return@use
                    }
                    persist(key, request, session.etag ?: stored?.etag, session.lastModified ?: stored?.lastModified)
                    when (session.code) {
                        206 -> {
                            if (!HttpRange.matchesOffset(session.contentRange, offset)) {
                                store.truncatePart(key)
                                failures += 1
                                if (!retryWait(failures, userCancelled, interrupted)) {
                                    return if (userCancelled()) cancel(key, request, restarted, note, dutchNotes)
                                    else pause(key, request, restarted, note, text(dutchNotes, "Ongeldige Content-Range", "Invalid Content-Range"))
                                }
                                return@use
                            }
                            val total = HttpRange.parse(session.contentRange)?.total ?: request.expectedSize
                            when (val copy = appendStream(key, session, offset, total, userCancelled, interrupted, onProgress)) {
                                CopyStatus.CANCELLED -> return cancel(key, request, restarted, note, dutchNotes)
                                CopyStatus.INTERRUPTED -> return pause(key, request, restarted, note, text(dutchNotes, "Download onderbroken", "Download interrupted"))
                                CopyStatus.DROPPED -> {
                                    persist(key, request)
                                    failures += 1
                                    if (!retryWait(failures, userCancelled, interrupted)) {
                                        return if (userCancelled()) cancel(key, request, restarted, note, dutchNotes)
                                        else pause(key, request, restarted, note, text(dutchNotes, "Download onderbroken", "Download interrupted"))
                                    }
                                }
                                CopyStatus.DONE -> {
                                    val finished = finishOrRetry(key, request, total, restarted, note, userCancelled, interrupted, dutchNotes)
                                    if (finished != null) return finished
                                    failures += 1
                                    if (!retryWait(failures, userCancelled, interrupted)) {
                                        return if (userCancelled()) cancel(key, request, restarted, note, dutchNotes)
                                        else pause(key, request, restarted, note, text(dutchNotes, "Download onderbroken", "Download interrupted"))
                                    }
                                }
                            }
                        }
                        200 -> {
                            var start = 0L
                            if (offset > 0L) {
                                store.truncatePart(key)
                                restarted = true
                                note = if (dutchNotes) {
                                    "Camera ondersteunt geen hervatten — opnieuw gestart"
                                } else {
                                    "Camera doesn't support resume — restarted"
                                }
                                start = 0L
                            }
                            val total = session.contentLength ?: request.expectedSize
                            when (val copy = appendStream(key, session, start, total, userCancelled, interrupted, onProgress)) {
                                CopyStatus.CANCELLED -> return cancel(key, request, restarted, note, dutchNotes)
                                CopyStatus.INTERRUPTED -> return pause(key, request, restarted, note, text(dutchNotes, "Download onderbroken", "Download interrupted"))
                                CopyStatus.DROPPED -> {
                                    persist(key, request)
                                    failures += 1
                                    if (!retryWait(failures, userCancelled, interrupted)) {
                                        return if (userCancelled()) cancel(key, request, restarted, note, dutchNotes)
                                        else pause(key, request, restarted, note, text(dutchNotes, "Download onderbroken", "Download interrupted"))
                                    }
                                }
                                CopyStatus.DONE -> {
                                    val finished = finishOrRetry(key, request, total, restarted, note, userCancelled, interrupted, dutchNotes)
                                    if (finished != null) return finished
                                    failures += 1
                                    if (!retryWait(failures, userCancelled, interrupted)) {
                                        return if (userCancelled()) cancel(key, request, restarted, note, dutchNotes)
                                        else pause(key, request, restarted, note, text(dutchNotes, "Download onderbroken", "Download interrupted"))
                                    }
                                }
                            }
                        }
                        else -> {
                            persist(key, request)
                            failures += 1
                            if (!retryWait(failures, userCancelled, interrupted)) {
                                return if (userCancelled()) cancel(key, request, restarted, note, dutchNotes)
                                else pause(key, request, restarted, note, "HTTP ${session.code}")
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                if (userCancelled()) return cancel(key, request, restarted, note, dutchNotes)
                persist(key, request)
                if (interrupted()) return pause(key, request, restarted, note, e.message)
                failures += 1
                if (!retryWait(failures, userCancelled, interrupted)) {
                    return if (userCancelled()) cancel(key, request, restarted, note, dutchNotes)
                    else pause(key, request, restarted, note, e.javaClass.simpleName + ": " + (e.message ?: text(dutchNotes, "downloadfout", "download error")))
                }
            }
        }
    }

    fun discard(url: String, filename: String) {
        store.delete(store.keyFor(url, filename))
    }

    private fun retryWait(failures: Int, userCancelled: () -> Boolean, interrupted: () -> Boolean): Boolean {
        if (failures > MAX_AUTO_RETRIES) return false
        if (userCancelled() || interrupted()) return false
        sleeper(BACKOFF_MS[(failures - 1).coerceIn(0, BACKOFF_MS.lastIndex)])
        return !userCancelled() && !interrupted()
    }

    private fun appendStream(
        key: String,
        session: DownloadHttpSession,
        startOffset: Long,
        total: Long?,
        userCancelled: () -> Boolean,
        interrupted: () -> Boolean,
        onProgress: (Long, Long?) -> Unit,
    ): CopyStatus {
        val rawInput = session.stream ?: return CopyStatus.DROPPED
        val part = store.partFile(key)
        part.parentFile?.mkdirs()
        return try {
            BufferedInputStream(rawInput, BUFFER).use { input ->
            FileOutputStream(part, startOffset > 0L).use { raw ->
                BufferedOutputStream(raw, BUFFER).use { out ->
                    val buf = ByteArray(BUFFER)
                    var written = startOffset
                    onProgress(written, total)
                    while (true) {
                        if (userCancelled()) return CopyStatus.CANCELLED
                        if (interrupted() || session.call.isCanceled()) {
                            return if (userCancelled()) CopyStatus.CANCELLED else CopyStatus.INTERRUPTED
                        }
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        written += n
                        onProgress(written, total)
                    }
                    out.flush()
                }
            }
            }
            persist(key, sidecarRequest(key, total))
            CopyStatus.DONE
        } catch (_: Exception) {
            persist(key, sidecarRequest(key, total))
            if (userCancelled()) CopyStatus.CANCELLED
            else if (interrupted() || session.call.isCanceled()) CopyStatus.INTERRUPTED
            else CopyStatus.DROPPED
        }
    }

    private fun finishOrRetry(
        key: String,
        request: SdDownloadRequest,
        total: Long?,
        restarted: Boolean,
        note: String?,
        userCancelled: () -> Boolean,
        interrupted: () -> Boolean,
        dutchNotes: Boolean,
    ): SdDownloadOutcome? {
        val expected = knownSize(key, request, total)
        val size = store.partSize(key)
        if (expected == null) {
            persist(key, request)
            return pause(
                key,
                request,
                restarted,
                note,
                text(dutchNotes, "Grootte onbekend — deel bewaard voor hervatten", "Size unknown — part kept for resume"),
            )
        }
        if (size < expected) {
            persist(key, request)
            return null
        }
        if (userCancelled()) return cancel(key, request, restarted, note, dutchNotes)
        if (interrupted()) return pause(key, request, restarted, note, text(dutchNotes, "Download onderbroken", "Download interrupted"))
        return publishIfComplete(key, request, expected, restarted, note, dutchNotes)
    }

    private fun publishIfComplete(
        key: String,
        request: SdDownloadRequest,
        total: Long?,
        restarted: Boolean,
        note: String?,
        dutchNotes: Boolean = true,
    ): SdDownloadOutcome {
        val part = store.partFile(key)
        val size = part.length()
        val expected = knownSize(key, request, total)
        if (expected == null || size != expected) {
            persist(key, request)
            val detail = if (expected == null) {
                text(dutchNotes, "Grootte onbekend — deel bewaard voor hervatten", "Size unknown — part kept for resume")
            } else {
                text(dutchNotes, "Onvolledig: $size / $expected bytes", "Incomplete: $size / $expected bytes")
            }
            return pause(key, request, restarted, note, detail)
        }
        var pending: PendingMediaSave? = null
        return try {
            pending = sink.openPending(request.remoteFilename)
            BufferedInputStream(FileInputStream(part), BUFFER).use { input ->
                BufferedOutputStream(pending.output, BUFFER).use { out ->
                    val buf = ByteArray(BUFFER)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                    }
                    out.flush()
                }
            }
            val saved = sink.finish(pending)
            store.delete(key)
            SdDownloadOutcome(true, false, false, restarted, size, expected, saved, null, note, key)
        } catch (e: Exception) {
            pending?.let { sink.abort(it) }
            persist(key, request)
            pause(key, request, restarted, note, e.javaClass.simpleName + ": " + (e.message ?: "MediaStore"))
        }
    }

    private fun persist(
        key: String,
        request: SdDownloadRequest,
        etag: String? = store.readSidecar(key)?.etag,
        lastModified: String? = store.readSidecar(key)?.lastModified,
    ) {
        store.writeSidecar(
            key,
            SdDownloadSidecar(
                url = request.url,
                remoteFilename = request.remoteFilename,
                expectedSize = request.expectedSize ?: store.readSidecar(key)?.expectedSize,
                mimeType = request.mimeType,
                bytesDownloaded = store.partSize(key),
                etag = etag,
                lastModified = lastModified,
            ),
        )
    }

    private fun sidecarRequest(key: String, total: Long?): SdDownloadRequest {
        val sidecar = store.readSidecar(key)
        return SdDownloadRequest(
            url = sidecar?.url.orEmpty(),
            remoteFilename = sidecar?.remoteFilename.orEmpty(),
            expectedSize = total ?: sidecar?.expectedSize,
            mimeType = sidecar?.mimeType.orEmpty(),
        )
    }

    private fun knownSize(key: String, request: SdDownloadRequest, total: Long?): Long? {
        return total ?: request.expectedSize ?: store.readSidecar(key)?.expectedSize
    }

    private fun text(dutch: Boolean, nl: String, en: String): String = if (dutch) nl else en

    private fun cancel(
        key: String,
        request: SdDownloadRequest,
        restarted: Boolean,
        note: String?,
        dutchNotes: Boolean = true,
    ): SdDownloadOutcome {
        store.delete(key)
        return SdDownloadOutcome(
            false,
            true,
            false,
            restarted,
            0L,
            request.expectedSize,
            null,
            text(dutchNotes, "Download geannuleerd", "Download cancelled"),
            note,
            key,
        )
    }

    private fun pause(
        key: String,
        request: SdDownloadRequest,
        restarted: Boolean,
        note: String?,
        error: String?,
    ): SdDownloadOutcome {
        persist(key, request)
        return SdDownloadOutcome(false, false, true, restarted, store.partSize(key), request.expectedSize, null, error, note, key)
    }

    private enum class CopyStatus { DONE, DROPPED, CANCELLED, INTERRUPTED }

    companion object {
        const val BUFFER = 256 * 1024
        const val MAX_AUTO_RETRIES = 3
        val BACKOFF_MS = longArrayOf(1_000L, 2_000L, 4_000L, 8_000L)
    }
}
