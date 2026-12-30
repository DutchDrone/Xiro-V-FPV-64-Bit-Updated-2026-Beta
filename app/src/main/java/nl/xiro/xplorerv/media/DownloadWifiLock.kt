package nl.xiro.xplorerv.media

import android.content.Context
import nl.xiro.xplorerv.XiroApp
import java.util.concurrent.atomic.AtomicInteger

class DownloadWifiLock internal constructor(
    private val shared: FlightWifiLock,
) {
    constructor(context: Context) : this((context.applicationContext as XiroApp).flightWifiLock)

    private val held = AtomicInteger(0)

    @Synchronized
    fun acquire() {
        shared.acquire()
        held.incrementAndGet()
    }

    @Synchronized
    fun release() {
        if (held.get() <= 0) return
        held.decrementAndGet()
        shared.release()
    }

    @Synchronized
    fun releaseIfHeld() {
        while (held.get() > 0) {
            release()
        }
    }

    fun heldCount(): Int = held.get()
}
