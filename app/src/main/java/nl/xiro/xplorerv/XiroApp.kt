package nl.xiro.xplorerv

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import nl.xiro.xplorerv.data.LocaleController
import nl.xiro.xplorerv.data.SettingsRepository
import nl.xiro.xplorerv.net.DroneNetworkManager
import nl.xiro.xplorerv.net.DroneHttpClient
import nl.xiro.xplorerv.telemetry.NetworkSocketBinder
import nl.xiro.xplorerv.telemetry.PassiveTelemetryListener
import nl.xiro.xplorerv.telemetry.Udp6800LiveListener

@OptIn(UnstableApi::class)
class XiroApp : Application() {
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var localeController: LocaleController
        private set
    lateinit var networkManager: DroneNetworkManager
        private set
    lateinit var httpClient: DroneHttpClient
        private set
    lateinit var telemetryListener: PassiveTelemetryListener
        private set
    lateinit var udp6800Listener: Udp6800LiveListener
        private set
    lateinit var batteryAlerts: nl.xiro.xplorerv.telemetry.BatteryAlertMachine
        private set
    lateinit var batteryAlertPlayer: nl.xiro.xplorerv.telemetry.BatteryAlertPlayer
        private set
    lateinit var streamAlertPlayer: nl.xiro.xplorerv.telemetry.StreamAlertPlayer
        private set
    lateinit var voiceAlerts: nl.xiro.xplorerv.voice.FlightVoiceAlerts
        private set
    lateinit var gpsStore: nl.xiro.xplorerv.gps.EncryptedGpsStore
        private set
    lateinit var flightLog: nl.xiro.xplorerv.gps.FlightLogStore
        private set
    lateinit var flightSafety: nl.xiro.xplorerv.gps.FlightSafetyTicker
        private set
    val gpsFixSafety = nl.xiro.xplorerv.telemetry.GpsFixSafetyTracker()
    val timeSyncGate = nl.xiro.xplorerv.net.AutoTimeSyncGate()
    val sdDownloadActive = java.util.concurrent.atomic.AtomicBoolean(false)
    val cameraHttpGate = nl.xiro.xplorerv.net.CameraHttpGate()
    val recordingActive = java.util.concurrent.atomic.AtomicBoolean(false)
    lateinit var flightWifiLock: nl.xiro.xplorerv.media.FlightWifiLock
        private set
    lateinit var rtspSession: nl.xiro.xplorerv.net.RtspSessionHolder
        private set

    @Volatile
    var flyWifiLockSync: (() -> Unit)? = null

    override fun onCreate() {
        super.onCreate()
        if (nl.xiro.xplorerv.BuildConfig.DEBUG) {
            android.os.StrictMode.setThreadPolicy(
                android.os.StrictMode.ThreadPolicy.Builder()
                    .detectNetwork()
                    .penaltyLog()
                    .build(),
            )
        }
        nl.xiro.xplorerv.diag.CrashLogStore.install(this)
        nl.xiro.xplorerv.diag.CrashLogStore.migrateOnLaunch(this)
        nl.xiro.xplorerv.diag.CrashLogStore.captureHistoricalExits(this)
        settingsRepository = SettingsRepository(this)
        kotlinx.coroutines.runBlocking {
            settingsRepository.migrateStreamPresetV1519()
            settingsRepository.migratePhotoAutoSwitchV1521()
            settingsRepository.migrateWifiTuningV1522()
        }
        localeController = LocaleController(this)
        localeController.update(nl.xiro.xplorerv.data.AppLanguage.SYSTEM)
        networkManager = DroneNetworkManager(this)
        httpClient = DroneHttpClient(networkManager, cameraHttpGate)
        flightWifiLock = nl.xiro.xplorerv.media.FlightWifiLock(this)
        rtspSession = nl.xiro.xplorerv.net.RtspSessionHolder(this, networkManager)
        telemetryListener = PassiveTelemetryListener(NetworkSocketBinder(networkManager))
        udp6800Listener = Udp6800LiveListener(NetworkSocketBinder(networkManager))
        batteryAlerts = nl.xiro.xplorerv.telemetry.BatteryAlertMachine()
        batteryAlertPlayer = nl.xiro.xplorerv.telemetry.BatteryAlertPlayer(this)
        streamAlertPlayer = nl.xiro.xplorerv.telemetry.StreamAlertPlayer(this)
        voiceAlerts = runCatching { nl.xiro.xplorerv.voice.FlightVoiceAlerts(this) }
            .getOrElse { nl.xiro.xplorerv.voice.FlightVoiceAlerts(this) }
        gpsStore = runCatching { nl.xiro.xplorerv.gps.EncryptedGpsStore.create(this) }
            .getOrElse {
                nl.xiro.xplorerv.gps.EncryptedGpsStore(
                    java.io.File(filesDir, nl.xiro.xplorerv.gps.EncryptedGpsStore.FILE_NAME),
                    nl.xiro.xplorerv.gps.AndroidKeystoreGpsCrypto(),
                )
            }
        flightLog = nl.xiro.xplorerv.gps.FlightLogStore.create(this)
        flightSafety = nl.xiro.xplorerv.gps.FlightSafetyTicker(this)
    }

    override fun onTerminate() {
        runCatching { voiceAlerts.shutdown() }
        super.onTerminate()
    }
}
