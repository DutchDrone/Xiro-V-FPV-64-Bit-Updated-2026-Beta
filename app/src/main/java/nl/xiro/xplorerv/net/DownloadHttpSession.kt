package nl.xiro.xplorerv.net

import okhttp3.Call
import okhttp3.Response
import java.io.Closeable
import java.io.InputStream

class DownloadHttpSession(
    val call: Call,
    private val response: Response,
) : Closeable {
    val code: Int = response.code
    val contentLength: Long? = response.body?.contentLength()?.takeIf { it >= 0 }
    val contentRange: String? = response.header("Content-Range")
    val etag: String? = response.header("ETag")
    val lastModified: String? = response.header("Last-Modified")
    val stream: InputStream? = response.body?.byteStream()

    override fun close() {
        runCatching { response.close() }
    }
}
