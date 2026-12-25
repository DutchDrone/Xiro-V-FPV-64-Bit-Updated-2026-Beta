package nl.xiro.xplorerv.net

/**
 * Eén automatische tijd-sync per camera-connect-epoch.
 * Een nieuwe epoch begint als de camera van onbereikbaar naar bereikbaar gaat.
 */
class AutoTimeSyncGate {
    @Volatile
    private var reachable = false

    @Volatile
    private var syncedThisEpoch = false

    @Synchronized
    fun onCameraReachable(enabled: Boolean): Boolean {
        if (!reachable) {
            reachable = true
            syncedThisEpoch = false
        }
        if (!enabled || syncedThisEpoch) return false
        syncedThisEpoch = true
        return true
    }

    @Synchronized
    fun onCameraUnreachable() {
        reachable = false
        syncedThisEpoch = false
    }

    @Synchronized
    fun alreadySyncedThisEpoch(): Boolean = reachable && syncedThisEpoch
}
