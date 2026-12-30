package nl.xiro.xplorerv.net

import android.os.NetworkOnMainThreadException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CancellationException
import kotlin.coroutines.cancellation.CancellationException as CoroutineCancellationException

/**
 * Only genuine network outcomes count as an identity miss.
 * Programming and environment failures stay out of the miss streak.
 */
object IdentityProbeClassifier {
    fun isGenuineNetworkFailure(error: Throwable): Boolean {
        if (isProgrammingOrEnvironment(error)) return false
        var current: Throwable? = error
        val seen = HashSet<Throwable>()
        while (current != null && seen.add(current)) {
            when (current) {
                is SocketTimeoutException,
                is ConnectException,
                is NoRouteToHostException,
                is UnknownHostException,
                is SocketException,
                is InterruptedIOException,
                is IOException,
                -> return true
            }
            current = current.cause
        }
        return false
    }

    fun isProgrammingOrEnvironment(error: Throwable): Boolean {
        var current: Throwable? = error
        val seen = HashSet<Throwable>()
        while (current != null && seen.add(current)) {
            when (current) {
                is NetworkOnMainThreadException,
                is SecurityException,
                is InterruptedException,
                is CancellationException,
                is CoroutineCancellationException,
                -> return true
            }
            current = current.cause
        }
        return false
    }
}
