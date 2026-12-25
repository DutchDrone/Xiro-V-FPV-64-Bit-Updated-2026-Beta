package nl.xiro.xplorerv.media

import android.content.Context
import nl.xiro.xplorerv.XiroApp

class DownloadWifiLock(context: Context) {
    private val shared = (context.applicationContext as XiroApp).flightWifiLock

    fun acquire() {
        shared.acquire()
    }

    fun release() {
        shared.release()
    }
}
