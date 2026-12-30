package nl.xiro.xplorerv.net

import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

/**
 * A6: one shared OkHttp connection pool + dispatcher.
 * Per-action clients are newBuilder() copies that keep the same pool.
 * Network epoch changes evict idle sockets so a new Wi-Fi bind cannot reuse a dead route.
 */
class SharedHttpPool(
    private val socketFactory: () -> SocketFactory,
    private val lookup: (String) -> List<InetAddress>,
    private val epoch: () -> Long,
) {
    val dispatcher: Dispatcher = Dispatcher().apply {
        maxRequests = 2
        maxRequestsPerHost = 1
    }

    val connectionPool: ConnectionPool = ConnectionPool(4, 30, TimeUnit.SECONDS)

    @Volatile
    private var boundEpoch: Long = Long.MIN_VALUE

    @Volatile
    private var shared: OkHttpClient? = null

    val maxRequestsPerHost: Int get() = dispatcher.maxRequestsPerHost
    val maxRequests: Int get() = dispatcher.maxRequests

    fun client(timeoutMs: Int, download: Boolean = false): OkHttpClient {
        val base = baseClient()
        val timeout = timeoutMs.toLong().coerceAtLeast(if (download) 8_000L else 500L)
        val builder = base.newBuilder()
            .connectTimeout(timeout, TimeUnit.MILLISECONDS)
            .writeTimeout(if (download) 60_000L else timeout, TimeUnit.MILLISECONDS)
            .readTimeout(if (download) 60_000L else timeout, TimeUnit.MILLISECONDS)
        if (download) {
            builder.callTimeout(0, TimeUnit.MILLISECONDS)
            builder.socketFactory(TunedSocketFactory(socketFactory()))
        } else {
            builder.callTimeout((timeout * 2).coerceAtLeast(timeout + 500), TimeUnit.MILLISECONDS)
        }
        return builder.build()
    }

    fun sharesPool(client: OkHttpClient): Boolean = client.connectionPool === connectionPool

    fun sharesDispatcher(client: OkHttpClient): Boolean = client.dispatcher === dispatcher

    @Synchronized
    private fun baseClient(): OkHttpClient {
        val nowEpoch = epoch()
        val current = shared
        if (current != null && boundEpoch == nowEpoch) return current
        current?.connectionPool?.evictAll()
        val built = OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(connectionPool)
            .socketFactory(socketFactory())
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> = lookup(hostname)
            })
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
        shared = built
        boundEpoch = nowEpoch
        return built
    }
}
