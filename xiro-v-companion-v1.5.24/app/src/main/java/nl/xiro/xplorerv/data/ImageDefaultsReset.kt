package nl.xiro.xplorerv.data

object ImageDefaultsReset {
    fun apply(current: AppSettings): AppSettings {
        return current.copy(
            sharpening = "off",
            streamPreset = "sharp",
            bufferPreset = "balanced",
            rtspTransport = RtspTransport.AUTO,
            gpsMasked = true,
            gpsRedacted = true,
            photoAutoModeSwitch = false,
            photoModePar = "0",
            decoderLowLatency = false,
            wifiLowLatencyLock = true,
            showWifiHudBadge = true,
            customLiveBitrateMbps = nl.xiro.xplorerv.net.LiveStreamBitrate.DEFAULT_MBPS,
            liveEdgeCatchUpMs = nl.xiro.xplorerv.net.LiveEdgeThreshold.DEFAULT_MS,
        )
    }
}
