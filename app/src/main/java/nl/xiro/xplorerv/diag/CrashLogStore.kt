package nl.xiro.xplorerv.diag

import android.content.Context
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
}
