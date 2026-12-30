package nl.xiro.xplorerv.media

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import java.util.concurrent.atomic.AtomicInteger

interface WifiLockHandle {
    fun acquire()
    fun release()
    fun isHeld(): Boolean
}

fun interface WifiLockFactory {
    fun create(): WifiLockHandle
}

/**
 * Ref-counted Wi-Fi lock for Fly RTSP and SD downloads.
 * The local refcount increments only after acquire() succeeds.
 */
class FlightWifiLock internal constructor(
    private val factory: WifiLockFactory,
) {
    constructor(context: Context) : this(AndroidWifiLockFactory(context))

    private val refs = AtomicInteger(0)
    private var lock: WifiLockHandle? = null

    @Volatile
    var lastError: String? = null
        private set

    @Synchronized
    fun acquire() {
        val current = lock
        if (current != null && current.isHeld()) {
            refs.incrementAndGet()
            lastError = null
            return
        }
        val created = try {
            factory.create().also { it.acquire() }
        } catch (t: Throwable) {
            lastError = t.javaClass.simpleName + ": " + (t.message ?: "WifiLock acquire failed")
            lock = null
            return
        }
        if (!created.isHeld()) {
            lastError = "WifiLock acquire returned without holding the lock"
            runCatching { created.release() }
            lock = null
            return
        }
        lock = created
        refs.incrementAndGet()
        lastError = null
    }

    @Synchronized
    fun release() {
        if (refs.get() <= 0) {
            releaseHeldLocked()
            refs.set(0)
            return
        }
        val left = refs.decrementAndGet()
        if (left <= 0) {
            refs.set(0)
            releaseHeldLocked()
        }
    }

    @Synchronized
    fun releaseAll() {
        refs.set(0)
        releaseHeldLocked()
    }

    fun heldCount(): Int = refs.get()

    fun isHeld(): Boolean = lock?.isHeld() == true

    fun snapshot(): WifiLockSnapshot = WifiLockSnapshot(
        acquired = isHeld(),
        refCount = refs.get(),
        lastError = lastError,
    )

    private fun releaseHeldLocked() {
        runCatching {
            val held = lock
            if (held != null && held.isHeld()) held.release()
        }
        lock = null
    }
}

data class WifiLockSnapshot(
    val acquired: Boolean,
    val refCount: Int,
    val lastError: String?,
)

private class AndroidWifiLockFactory(context: Context) : WifiLockFactory {
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    override fun create(): WifiLockHandle {
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            @Suppress("DEPRECATION")
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
        val created = wifi.createWifiLock(mode, "xiro-flight")
        created.setReferenceCounted(false)
        return object : WifiLockHandle {
            override fun acquire() = created.acquire()
            override fun release() = created.release()
            override fun isHeld(): Boolean = created.isHeld
        }
    }
}
