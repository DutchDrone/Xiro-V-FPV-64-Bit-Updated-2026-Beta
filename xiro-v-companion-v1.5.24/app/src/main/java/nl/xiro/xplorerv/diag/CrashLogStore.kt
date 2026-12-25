package nl.xiro.xplorerv.diag

import android.content.Context
import nl.xiro.xplorerv.telemetry.GpsRedactor
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local-only last-crash store. No network.
 */
object CrashLogStore {
    private const val FILE_NAME = "last_crash.txt"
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
        val body = buildString {
            appendLine("XIRO V Companion crash")
            appendLine("time=$stamp")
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

    fun clear(context: Context) {
        runCatching { file(context).delete() }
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
}
