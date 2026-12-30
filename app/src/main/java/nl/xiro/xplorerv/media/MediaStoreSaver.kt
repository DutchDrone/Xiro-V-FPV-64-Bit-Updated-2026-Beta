package nl.xiro.xplorerv.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

data class PendingMediaSave(
    val uri: Uri?,
    val file: File?,
    val output: OutputStream,
    val displayPath: String,
)

interface MediaSaveSink {
    fun openPending(fileName: String): PendingMediaSave
    fun finish(pending: PendingMediaSave): String
    fun abort(pending: PendingMediaSave)
}

object MediaStoreSaver : MediaSaveSink {
    @Volatile
    var appContext: Context? = null

    fun bind(context: Context) {
        appContext = context.applicationContext
    }

    fun save(context: Context, fileName: String, bytes: ByteArray): String {
        bind(context)
        val pending = openPending(fileName)
        pending.output.use { it.write(bytes) }
        return finish(pending)
    }

    override fun openPending(fileName: String): PendingMediaSave {
        val context = appContext ?: throw IllegalStateException("MediaStoreSaver is not bound")
        return openPending(context, fileName)
    }

    override fun finish(pending: PendingMediaSave): String {
        val context = appContext ?: throw IllegalStateException("MediaStoreSaver is not bound")
        return finish(context, pending)
    }

    override fun abort(pending: PendingMediaSave) {
        val context = appContext ?: return
        abort(context, pending)
    }

    fun openPending(context: Context, fileName: String): PendingMediaSave {
        bind(context)
        val video = SdFiles.isVideoName(fileName)
        val mime = mimeType(fileName)
        val relative = relativePath(fileName)
        return if (Build.VERSION.SDK_INT >= 29) {
            val collection = if (video) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(collection, values)
                ?: throw IllegalStateException(
                    nl.xiro.xplorerv.data.UiCopy.t("MediaStore weigerde het bestand.", "MediaStore rejected the file."),
                )
            val output = resolver.openOutputStream(uri)
                ?: throw IllegalStateException(
                    nl.xiro.xplorerv.data.UiCopy.t("Kon niet naar MediaStore schrijven.", "Could not write to MediaStore."),
                )
            PendingMediaSave(uri, null, output, "$relative/$fileName")
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(
                    if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES,
                ),
                "XIRO V",
            )
            if (!dir.exists() && !dir.mkdirs()) {
                throw IllegalStateException(
                    nl.xiro.xplorerv.data.UiCopy.t(
                        "Map ${dir.absolutePath} kon niet worden gemaakt.",
                        "Could not create folder ${dir.absolutePath}.",
                    ),
                )
            }
            val outFile = File(dir, fileName)
            PendingMediaSave(null, outFile, FileOutputStream(outFile), outFile.absolutePath)
        }
    }

    fun finish(context: Context, pending: PendingMediaSave): String {
        pending.output.close()
        if (pending.uri != null && Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            context.contentResolver.update(pending.uri, values, null, null)
            return pending.displayPath
        }
        return pending.file?.absolutePath ?: pending.displayPath
    }

    fun abort(context: Context, pending: PendingMediaSave) {
        try {
            pending.output.close()
        } catch (_: Exception) {
        }
        if (pending.uri != null) {
            context.contentResolver.delete(pending.uri, null, null)
        } else {
            pending.file?.delete()
        }
    }

    fun relativePath(fileName: String): String {
        return if (SdFiles.isVideoName(fileName)) {
            "Movies/XIRO V"
        } else {
            "Pictures/XIRO V"
        }
    }

    fun mimeType(fileName: String): String = when {
        fileName.endsWith(".jpg", true) || fileName.endsWith(".jpeg", true) -> "image/jpeg"
        fileName.endsWith(".png", true) -> "image/png"
        fileName.endsWith(".mov", true) -> "video/quicktime"
        SdFiles.isVideoName(fileName) -> "video/mp4"
        else -> "application/octet-stream"
    }
}

class FileMediaSink(private val directory: File) : MediaSaveSink {
    override fun openPending(fileName: String): PendingMediaSave {
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException(
                nl.xiro.xplorerv.data.UiCopy.t(
                    "Map ${directory.absolutePath} kon niet worden gemaakt.",
                    "Could not create folder ${directory.absolutePath}.",
                ),
            )
        }
        val outFile = File(directory, fileName)
        return PendingMediaSave(null, outFile, FileOutputStream(outFile), outFile.absolutePath)
    }

    override fun finish(pending: PendingMediaSave): String {
        pending.output.close()
        return pending.file?.absolutePath ?: pending.displayPath
    }

    override fun abort(pending: PendingMediaSave) {
        try {
            pending.output.close()
        } catch (_: Exception) {
        }
        pending.file?.delete()
    }
}
