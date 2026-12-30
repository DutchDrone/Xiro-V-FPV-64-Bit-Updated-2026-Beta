package nl.xiro.xplorerv.diag

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.content.FileProvider
import java.io.File

object UnifiedLogShare {
    const val AUTHORITY_SUFFIX = ".fileprovider"
    const val CLIPBOARD_MAX_CHARS = 100_000
    const val SHARE_EXTRA_MAX_BYTES = 100_000

    fun copyToClipboard(context: Context, text: String, title: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(title, capClipboard(text)))
    }

    fun capClipboard(text: String): String {
        if (text.length <= CLIPBOARD_MAX_CHARS) return text
        return text.take(CLIPBOARD_MAX_CHARS) + "\n[truncated]"
    }

    fun writeExportFile(context: Context, text: String, fileName: String = UnifiedLogExport.FILE_NAME): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(text)
        return file
    }

    fun shareIntent(context: Context, file: File, title: String): Intent {
        val uri = FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(title, uri)
        }
    }

    fun shareFile(context: Context, file: File, title: String, chooser: String) {
        context.startActivity(Intent.createChooser(shareIntent(context, file, title), chooser))
    }

    fun shareText(context: Context, text: String, title: String, chooser: String, fileName: String) {
        val file = writeExportFile(context, text, fileName)
        shareFile(context, file, title, chooser)
    }

    fun extraBytes(intent: Intent): Int {
        val extras: Bundle = intent.extras ?: return 0
        var total = 0
        for (key in extras.keySet()) {
            val value = extras.get(key) ?: continue
            total += key.toByteArray(Charsets.UTF_8).size
            total += value.toString().toByteArray(Charsets.UTF_8).size
        }
        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                val item = clip.getItemAt(i)
                total += item.text?.toString()?.toByteArray(Charsets.UTF_8)?.size ?: 0
                total += item.uri?.toString()?.toByteArray(Charsets.UTF_8)?.size ?: 0
            }
        }
        return total
    }
}
