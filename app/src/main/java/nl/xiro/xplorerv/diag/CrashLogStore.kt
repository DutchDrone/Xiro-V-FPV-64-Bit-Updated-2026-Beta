package nl.xiro.xplorerv.diag

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import nl.xiro.xplorerv.telemetry.GpsRedactor
import nl.xiro.xplorerv.telemetry.LinkEventLog
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Local-only last-crash store. No network.
 */
object CrashLogStore {
    private const val FILE_NAME = "last_crash.txt"
    private const val NOTE_FILE = "last_crash_cleared.txt"
    private const val EXIT_FILE = "last_exit.txt"
    private const val EXIT_SEEN_FILE = "last_exit_seen.txt"
    private const val EXIT_TIMESTAMPS_FILE = "last_exit_timestamps.txt"
    const val TIMESTAMP_PATTERN = "yyyy-MM-dd'T'HH:mm:ss.SSSXXX"

    fun formatTimestamp(date: Date = Date()): String {
        return SimpleDateFormat(TIMESTAMP_PATTERN, Locale.US).format(date)
    }

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                write(app, thread, error)
            } catch (_: Throwable) {
            } finally {
                previous?.uncaughtException(thread, error)
            }
        }
    }

    fun write(context: Context, thread: Thread, error: Throwable) {
        val stamp = formatTimestamp(Date())
        val stack = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val versionName = currentVersionName()
        val versionCode = currentVersionCode()
        val body = buildString {
            appendLine("XIRO V Companion crash")
            appendLine("time=$stamp")
            appendLine("versionName=$versionName")
            appendLine("versionCode=$versionCode")
            appendLine("thread=${thread.name}")
            appendLine("${error.javaClass.name}: ${error.message}")
            appendLine(stack)
        }
        writeAtomically(file(context), GpsRedactor.sanitizeText(body))
    }

    fun read(context: Context): String? {
        val target = file(context)
        if (!target.exists()) return null
        return runCatching { target.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun readSanitized(context: Context): String? {
        return read(context)?.let { GpsRedactor.sanitizeText(it) }
    }

    fun exportText(context: Context, nowMs: Long = System.currentTimeMillis(), dutch: Boolean = false): String? {
        val note = readNote(context)
        val raw = readSanitized(context)
        if (raw.isNullOrBlank()) return note
        val labeled = label(raw, nowMs, dutch)
        return if (note.isNullOrBlank()) labeled else "$note\n$labeled"
    }

    fun label(raw: String, nowMs: Long = System.currentTimeMillis(), dutch: Boolean = false): String {
        val versionName = field(raw, "versionName") ?: "—"
        val versionCode = field(raw, "versionCode")?.toIntOrNull()
        val time = field(raw, "time")
        val age = ageLabel(time, nowMs, dutch)
        val older = versionCode == null || versionCode < currentVersionCode()
        val olderLabel = if (older) {
            if (dutch) "oudere versie" else "older version"
        } else {
            if (dutch) "huidige versie" else "current version"
        }
        return buildString {
            appendLine("crashVersionName=$versionName")
            appendLine("crashVersionCode=${versionCode ?: "—"}")
            appendLine("crashAge=$age")
            appendLine("crashLabel=$olderLabel")
            append(raw)
        }.trim()
    }

    fun captureHistoricalExits(context: Context) {
        if (Build.VERSION.SDK_INT < 30) return
        val app = context.applicationContext
        val manager = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        val reasons = runCatching {
            manager.getHistoricalProcessExitReasons(app.packageName, 0, 5)
        }.getOrDefault(emptyList())
        val interesting = setOf(
            ApplicationExitInfo.REASON_CRASH,
            ApplicationExitInfo.REASON_CRASH_NATIVE,
            ApplicationExitInfo.REASON_ANR,
            ApplicationExitInfo.REASON_LOW_MEMORY,
        )
        val seen = readSeenTimestamps(app).toMutableSet()
        val fresh = reasons.filter { info ->
            info.reason in interesting && seen.add(info.timestamp.toString())
        }
        if (fresh.isEmpty()) return
        val body = buildString {
            appendLine("XIRO V Companion process exit")
            appendLine("time=${formatTimestamp()}")
            appendLine("versionName=${currentVersionName()}")
            appendLine("versionCode=${currentVersionCode()}")
            fresh.forEach { info ->
                appendLine("reason=${reasonName(info.reason)}")
                appendLine("timestamp=${info.timestamp}")
                appendLine("description=${info.description ?: "—"}")
                appendLine("trace:")
                appendLine(readTrace(info))
            }
            appendLine("linkEvents:")
            LinkEventLog.snapshot().takeLast(30).forEach { event ->
                appendLine("${event.channel} ${event.kind} ${event.reason}")
            }
        }
        writeAtomically(exitFile(app), GpsRedactor.sanitizeText(body))
        writeAtomically(timestampsFile(app), seen.joinToString("\n"))
        runCatching { seenFile(app).delete() }
    }

    fun pendingDialogText(context: Context): String? {
        if (seenFile(context).exists()) return null
        val exit = runCatching { exitFile(context).takeIf { it.exists() }?.readText() }.getOrNull()
        val crash = readSanitized(context)
        val combined = listOfNotNull(exit?.takeIf { it.isNotBlank() }, crash).joinToString("\n\n")
        return combined.takeIf { it.isNotBlank() }?.let { GpsRedactor.sanitizeText(it) }
    }

    fun markDialogSeen(context: Context) {
        writeAtomically(seenFile(context), formatTimestamp())
    }

    fun migrateOnLaunch(context: Context) {
        val raw = read(context) ?: return
        val stored = field(raw, "versionCode")?.toIntOrNull()
        val current = currentVersionCode()
        if (stored != null && stored >= current) return
        val versionName = field(raw, "versionName") ?: "—"
        val note = "cleared crash from older version versionName=$versionName versionCode=${stored ?: "—"}"
        writeAtomically(noteFile(context), note)
        runCatching { LinkEventLog.record("app", "info", note) }
        clear(context, keepNote = true)
    }

    fun clear(context: Context, keepNote: Boolean = false) {
        runCatching { file(context).delete() }
        runCatching { exitFile(context).delete() }
        runCatching { seenFile(context).delete() }
        if (!keepNote) {
            runCatching { noteFile(context).delete() }
        }
    }

    fun readNote(context: Context): String? {
        val target = noteFile(context)
        if (!target.exists()) return null
        return runCatching { target.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun field(raw: String, name: String): String? {
        return raw.lineSequence().firstOrNull { it.startsWith("$name=") }?.substringAfter("=")?.trim()
    }

    private fun ageLabel(time: String?, nowMs: Long, dutch: Boolean): String {
        if (time.isNullOrBlank()) return if (dutch) "onbekend" else "unknown"
        val parsed = runCatching {
            SimpleDateFormat(TIMESTAMP_PATTERN, Locale.US).parse(time)?.time
        }.getOrNull() ?: return if (dutch) "onbekend" else "unknown"
        val ageMs = (nowMs - parsed).coerceAtLeast(0L)
        val days = TimeUnit.MILLISECONDS.toDays(ageMs)
        val hours = TimeUnit.MILLISECONDS.toHours(ageMs)
        return when {
            days > 0L -> if (dutch) "${days}d" else "${days}d"
            hours > 0L -> if (dutch) "${hours}u" else "${hours}h"
            else -> if (dutch) "${TimeUnit.MILLISECONDS.toMinutes(ageMs)}m" else "${TimeUnit.MILLISECONDS.toMinutes(ageMs)}m"
        }
    }

    private fun currentVersionName(): String {
        return runCatching { nl.xiro.xplorerv.BuildConfig.VERSION_NAME }.getOrDefault("1.5.32")
    }

    private fun currentVersionCode(): Int {
        return runCatching { nl.xiro.xplorerv.BuildConfig.VERSION_CODE }.getOrDefault(38)
    }

    private fun writeAtomically(target: File, body: String) {
        target.parentFile?.mkdirs()
        FileOutputStream(target).use { out ->
            out.write(body.toByteArray(Charsets.UTF_8))
            out.flush()
            out.fd.sync()
        }
    }

    private fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    private fun noteFile(context: Context): File = File(context.filesDir, NOTE_FILE)

    private fun exitFile(context: Context): File = File(context.filesDir, EXIT_FILE)

    private fun seenFile(context: Context): File = File(context.filesDir, EXIT_SEEN_FILE)

    private fun timestampsFile(context: Context): File = File(context.filesDir, EXIT_TIMESTAMPS_FILE)

    private fun readSeenTimestamps(context: Context): Set<String> {
        val target = timestampsFile(context)
        if (!target.exists()) return emptySet()
        return runCatching { target.readLines().map { it.trim() }.filter { it.isNotEmpty() }.toSet() }
            .getOrDefault(emptySet())
    }

    private fun reasonName(reason: Int): String {
        return when (reason) {
            ApplicationExitInfo.REASON_CRASH -> "REASON_CRASH"
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "REASON_CRASH_NATIVE"
            ApplicationExitInfo.REASON_ANR -> "REASON_ANR"
            ApplicationExitInfo.REASON_LOW_MEMORY -> "REASON_LOW_MEMORY"
            else -> "REASON_$reason"
        }
    }

    private fun readTrace(info: ApplicationExitInfo): String {
        val stream = runCatching { info.traceInputStream }.getOrNull() ?: return "—"
        return stream.bufferedReader().useLines { lines ->
            lines.take(200).joinToString("\n")
        }.ifBlank { "—" }
    }
}
