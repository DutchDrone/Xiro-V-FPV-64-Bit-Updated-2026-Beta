package nl.xiro.xplorerv.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import nl.xiro.xplorerv.telemetry.LinkHealth
import nl.xiro.xplorerv.time.Clocks

object DroneConfirmWait {
    const val TIMEOUT_MS = LinkHealth.DRONE_CONFIRM_WAIT_MS
    const val POLL_MS = 100L

    suspend fun waitUntilAllowed(
        manager: DroneNetworkManager,
        timeoutMs: Long = TIMEOUT_MS,
    ): Boolean {
        val deadline = Clocks.elapsedRealtime() + timeoutMs
        while (true) {
            withContext(Dispatchers.IO) { manager.refresh() }
            if (manager.droneTrafficAllowed()) return true
            if (Clocks.elapsedRealtime() >= deadline) return manager.droneTrafficAllowed()
            delay(POLL_MS)
        }
    }
}
