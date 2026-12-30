package nl.xiro.xplorerv.media

object WifiLockPolicy {
    fun shouldHold(
        enabled: Boolean,
        activityStarted: Boolean,
        droneWifiReady: Boolean,
    ): Boolean = enabled && activityStarted && droneWifiReady

    fun modeName(sdkInt: Int): String {
        return if (sdkInt >= 29) "WIFI_MODE_FULL_LOW_LATENCY" else "WIFI_MODE_FULL_HIGH_PERF"
    }
}
