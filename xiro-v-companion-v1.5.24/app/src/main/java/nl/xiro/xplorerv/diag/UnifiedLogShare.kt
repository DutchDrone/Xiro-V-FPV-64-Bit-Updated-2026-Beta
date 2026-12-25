package nl.xiro.xplorerv.diag

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

object UnifiedLogShare {
    const val AUTHORITY_SUFFIX = ".fileprovider"

    fun copyToClipboard(context: Context, text: String, title: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(title, text))
    }

    fun writeExportFile(context: Context, text: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, UnifiedLogExport.FILE_NAME)
        file.writeText(text)
        return file
    }

    fun shareFile(context: Context, file: File, title: String, chooser: String) {
        val uri = FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(title, uri)
        }
        context.startActivity(Intent.createChooser(intent, chooser))
    }
}
