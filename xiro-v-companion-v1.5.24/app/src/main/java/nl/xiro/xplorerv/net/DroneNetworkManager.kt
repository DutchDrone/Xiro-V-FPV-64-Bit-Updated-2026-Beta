package nl.xiro.xplorerv.net

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nl.xiro.xplorerv.media.WifiLockSnapshot
import nl.xiro.xplorerv.time.Clocks
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket
import java.net.UnknownHostException
import javax.net.SocketFactory

class DroneNetworkManager(private val context: Context) {
    private val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    @Volatile
    var boundNetwork: Network? = null
        private set

    @Volatile
    var bindState: NetworkBindState = NetworkBindState.SEARCHING
        private set

    @Volatile
    var networkEpoch: Long = 0L
        private set

    @Volatile
    private var autoBind: Boolean = true

    @Volatile
    private var cameraIp: String = "192.168.1.254"

    @Volatile
    private var flightControllerIp: String = "192.168.2.254"

    @Volatile
    private var rssiUpdatedAtMs: Long = 0L

    @Volatile
    private var lastLoggedBind: String? = null

    @Volatile
    var wifiLockSnapshot: WifiLockSnapshot = WifiLockSnapshot(false, 0, null)

    private val lossDeduper = WifiLossDeduper()
    private var requestedCallback: ConnectivityManager.NetworkCallback? = null
    private var noInternetCallback: ConnectivityManager.NetworkCallback? = null

    private val _snapshot = MutableStateFlow(readSnapshot())
    val snapshot: StateFlow<WifiSnapshot> = _snapshot.asStateFlow()

    fun start(autoBindDroneWifi: Boolean) {
        autoBind = autoBindDroneWifi
        registerCallbacks()
        refresh()
    }

    fun updateTargets(cameraIp: String, flightControllerIp: String) {
        this.cameraIp = cameraIp
        this.flightControllerIp = flightControllerIp
        refresh()
    }

    fun updateAutoBind(enabled: Boolean) {
        autoBind = enabled
        applyBind()
        refresh()
    }

    fun updateWifiLock(snapshot: WifiLockSnapshot) {
        wifiLockSnapshot = snapshot
        val next = readSnapshot()
        if (next != _snapshot.value) _snapshot.value = next
    }

    fun refresh() {
        pickBestWifiNetwork()
        applyBind()
        val next = readSnapshot()
        if (next != _snapshot.value) {
            _snapshot.value = next
        }
    }

    fun isConfirmed(): Boolean = bindState == NetworkBindState.CONFIRMED && boundNetwork != null

    fun droneTrafficAllowed(): Boolean = isConfirmed() || testBypass()

    fun currentFingerprint(): String {
        val gateway = snapshot.value.gateway
        return DroneNetworkPolicy.fingerprint(cameraIp, gateway)
    }

    fun socketFactory(): SocketFactory {
        val network = boundNetwork
        return DroneTrafficGate.socketFactory(
            confirmed = isConfirmed(),
            boundFactory = network?.socketFactory,
            testBypass = testBypass(),
        )
    }

    fun bindSocket(socket: Socket) {
        try {
            boundNetwork?.bindSocket(socket)
        } catch (_: Exception) {
            // Binding kan falen als het netwerk net verdween; de probe toont dan de echte fout.
        }
    }

    fun bindSocket(socket: DatagramSocket) {
        try {
            boundNetwork?.bindSocket(socket)
        } catch (_: Exception) {
        }
    }

    fun lookup(host: String): Array<InetAddress> {
        val network = boundNetwork
        if (!droneTrafficAllowed()) {
            throw UnknownHostException(DroneTrafficGate.notConfirmedMessage(nl.xiro.xplorerv.data.UiLanguage.dutch))
        }
        return try {
            if (network != null) {
                network.getAllByName(host)
            } else if (testBypass()) {
                InetAddress.getAllByName(host)
            } else {
                throw UnknownHostException(DroneTrafficGate.notConfirmedMessage(nl.xiro.xplorerv.data.UiLanguage.dutch))
            }
        } catch (blocked: UnknownHostException) {
            throw blocked
        } catch (_: Throwable) {
            if (testBypass()) InetAddress.getAllByName(host)
            else throw UnknownHostException(DroneTrafficGate.notConfirmedMessage(nl.xiro.xplorerv.data.UiLanguage.dutch))
        }
    }

    fun hasSsidPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= 33) {
            granted(Manifest.permission.NEARBY_WIFI_DEVICES) || granted(Manifest.permission.ACCESS_FINE_LOCATION)
        } else {
            granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun registerCallbacks() {
        if (requestedCallback == null) {
            val wifiRequest = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            requestedCallback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    refresh()
                    if (lossDeduper.onRecovered(networkEpoch)) {
                        nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                            "wifi",
                            "rebind",
                            "Wi-Fi beschikbaar, opnieuw binden epoch=$networkEpoch",
                        )
                    }
                }
                override fun onLost(network: Network) {
                    handleLost(network)
                }
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = refresh()
                override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) = refresh()
            }
            try {
                connectivity.registerNetworkCallback(wifiRequest, requestedCallback!!)
            } catch (_: Exception) {
            }
        }
        if (noInternetCallback == null) {
            val noInternetWifi = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            noInternetCallback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    refresh()
                }

                override fun onLost(network: Network) {
                    handleLost(network)
                }
            }
            try {
                connectivity.requestNetwork(noInternetWifi, noInternetCallback!!)
            } catch (_: Exception) {
                // Sommige toestellen weigeren requestNetwork; we vallen terug op de actieve Wi-Fi.
            }
        }
    }

    private fun handleLost(network: Network) {
        val lostEpoch = networkEpoch
        if (boundNetwork != null && boundNetwork != network) {
            return
        }
        if (boundNetwork == network || boundNetwork == null) {
            boundNetwork = null
            bindState = NetworkBindState.SEARCHING
            networkEpoch += 1
        }
        refresh()
        if (lostEpoch != networkEpoch - 1 && lostEpoch != networkEpoch) {
            return
        }
        if (lossDeduper.onLost(lostEpoch)) {
            nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                "wifi",
                "drop",
                "drone-Wi-Fi verloren epoch=$lostEpoch",
            )
        }
    }

    private fun pickBestWifiNetwork() {
        val networks = connectivity.allNetworks
        val views = mutableListOf<NetworkLinkView>()
        val byId = linkedMapOf<String, Network>()
        for (network in networks) {
            val caps = connectivity.getNetworkCapabilities(network) ?: continue
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue
            val lp = connectivity.getLinkProperties(network)
            val ipv4 = lp?.linkAddresses?.firstOrNull { it.address is Inet4Address }
            val id = network.toString()
            byId[id] = network
            views += NetworkLinkView(
                networkId = id,
                wifi = true,
                deviceIp = ipv4?.address?.hostAddress,
                prefixLength = ipv4?.prefixLength,
                gateway = lp?.routes?.firstOrNull { it.isDefaultRoute }?.gateway?.hostAddress
                    ?: lp?.routes?.firstOrNull { it.gateway is Inet4Address }?.gateway?.hostAddress,
                routeDestinations = lp?.routes?.mapNotNull { route ->
                    val dest = route.destination?.address?.hostAddress ?: return@mapNotNull null
                    val prefix = route.destination?.prefixLength ?: 24
                    "$dest/$prefix"
                }.orEmpty(),
                hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            )
        }
        val decision = DroneNetworkPolicy.decide(views, cameraIp, flightControllerIp)
        val previous = boundNetwork
        val previousState = bindState
        if (decision.state == NetworkBindState.CONFIRMED) {
            val next = decision.selectedId?.let { byId[it] }
            if (next != null && (previous != next || previousState != NetworkBindState.CONFIRMED)) {
                networkEpoch += 1
            }
            boundNetwork = next
            bindState = if (next != null) NetworkBindState.CONFIRMED else NetworkBindState.SEARCHING
        } else {
            if (previous != null || previousState == NetworkBindState.CONFIRMED) {
                networkEpoch += 1
            }
            boundNetwork = null
            bindState = decision.state
        }
    }

    private fun applyBind() {
        val wantBind = autoBind && isConfirmed() && boundNetwork != null
        try {
            if (wantBind) {
                connectivity.bindProcessToNetwork(boundNetwork)
            } else {
                connectivity.bindProcessToNetwork(null)
            }
        } catch (t: Exception) {
            nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                "wifi",
                "drop",
                "bindProcessToNetwork ${t.javaClass.simpleName}: ${t.message ?: "—"}",
            )
        }
        val boundNow = wantBind && connectivity.boundNetworkForProcess == boundNetwork
        val label = if (boundNow) "bound" else "unbound"
        if (lastLoggedBind != label) {
            lastLoggedBind = label
            nl.xiro.xplorerv.telemetry.LinkEventLog.record(
                "wifi",
                "info",
                "bindProcessToNetwork $label autoBind=$autoBind confirmed=${isConfirmed()}",
            )
        }
    }

    private fun readSnapshot(): WifiSnapshot {
        val active = connectivity.activeNetwork
        val wifiNetwork = boundNetwork ?: connectivity.allNetworks.firstOrNull { network ->
            connectivity.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
        val caps = wifiNetwork?.let { connectivity.getNetworkCapabilities(it) }
        val lp = wifiNetwork?.let { connectivity.getLinkProperties(it) }
        val wifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val permission = hasSsidPermission()
        val ssid = if (permission) readSsid(caps) else null
        val ipv4 = lp?.linkAddresses?.firstOrNull { it.address is Inet4Address }
        val deviceIp = ipv4?.address?.hostAddress
        val prefix = ipv4?.prefixLength
        val subnet = if (deviceIp != null && prefix != null) prefixToMask(prefix) else null
        val gateway = lp?.routes?.firstOrNull { it.isDefaultRoute }?.gateway?.hostAddress
            ?: lp?.routes?.firstOrNull { it.gateway is Inet4Address }?.gateway?.hostAddress
        val mobile = connectivity.allNetworks.any { network ->
            connectivity.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        }
        val bound = autoBind && isConfirmed() && boundNetwork != null && connectivity.boundNetworkForProcess == boundNetwork
        val radio = readRadio(caps)
        val rssi = radio.rssiDbm
        if (rssi != null) rssiUpdatedAtMs = Clocks.elapsedRealtime()
        val rssiAge = if (rssi != null && rssiUpdatedAtMs > 0L) {
            (Clocks.elapsedRealtime() - rssiUpdatedAtMs).coerceAtLeast(0L)
        } else {
            null
        }
        val bars = rssi?.let { signalBars(it) }
        val dutch = nl.xiro.xplorerv.data.UiLanguage.dutch
        val note = buildString {
            if (!wifiConnected) append(if (dutch) "Geen Wi-Fi-verbinding. " else "No Wi-Fi connection. ")
            if (!permission) {
                append(
                    if (dutch) {
                        "SSID verborgen: locatie- of nearby-Wi-Fi-toestemming ontbreekt. "
                    } else {
                        "SSID hidden: location or nearby Wi-Fi permission missing. "
                    },
                )
            }
            if (mobile) {
                append(
                    if (dutch) {
                        "Mobiele data is actief; droneverkeer blijft geblokkeerd tot de drone-Wi-Fi bevestigd is. "
                    } else {
                        "Mobile data is active; drone traffic stays blocked until drone Wi-Fi is confirmed. "
                    },
                )
            }
            if (bindState != NetworkBindState.CONFIRMED) {
                append(
                    if (dutch) {
                        "Drone-Wi-Fi niet bevestigd (${bindState.name.lowercase()}, epoch=$networkEpoch). "
                    } else {
                        "Drone Wi-Fi not confirmed (${bindState.name.lowercase()}, epoch=$networkEpoch). "
                    },
                )
            }
            if (active != null && wifiNetwork != null && active != wifiNetwork && mobile) {
                append(
                    if (dutch) {
                        "Actief systeemnetwerk is niet de drone-Wi-Fi. "
                    } else {
                        "Active system network is not the drone Wi-Fi. "
                    },
                )
            }
        }.ifBlank { null }

        return WifiSnapshot(
            wifiConnected = wifiConnected,
            ssid = ssid,
            ssidPermissionGranted = permission,
            deviceIp = deviceIp,
            gateway = gateway,
            subnet = subnet,
            wifiBound = bound,
            boundNetworkLabel = boundNetwork?.toString(),
            mobileDataActive = mobile,
            note = note,
            rssiDbm = rssi,
            signalBars = bars,
            rssiAgeMs = rssiAge,
            bindState = bindState.name,
            networkEpoch = networkEpoch,
            wifiLockAcquired = wifiLockSnapshot.acquired,
            wifiLockRefCount = wifiLockSnapshot.refCount,
            wifiLockLastError = wifiLockSnapshot.lastError,
            linkSpeedMbps = radio.linkSpeedMbps,
            frequencyMhz = radio.frequencyMhz,
            channel = WifiChannel.fromMhz(radio.frequencyMhz),
            processBound = bound,
        )
    }

    private data class WifiRadio(
        val rssiDbm: Int?,
        val linkSpeedMbps: Int?,
        val frequencyMhz: Int?,
    )

    private fun readRadio(caps: NetworkCapabilities?): WifiRadio {
        return try {
            val info = wifiInfo(caps)
            val rssi = info?.rssi?.takeIf { DroneNetworkPolicy.validRssi(it) }
            val link = info?.linkSpeed?.takeIf { it > 0 }
            val freq = info?.frequency?.takeIf { it > 0 }
            WifiRadio(rssi, link, freq)
        } catch (_: SecurityException) {
            WifiRadio(null, null, null)
        } catch (_: Exception) {
            WifiRadio(null, null, null)
        }
    }

    @Suppress("DEPRECATION")
    private fun wifiInfo(caps: NetworkCapabilities?): WifiInfo? {
        return if (Build.VERSION.SDK_INT >= 29) {
            (caps?.transportInfo as? WifiInfo) ?: wifiManager.connectionInfo
        } else {
            wifiManager.connectionInfo
        }
    }

    private fun readRssi(caps: NetworkCapabilities?): Int? = readRadio(caps).rssiDbm

    @Suppress("DEPRECATION")
    private fun legacyRssi(): Int? = wifiManager.connectionInfo?.rssi

    @Suppress("DEPRECATION")
    private fun signalBars(rssi: Int): Int {
        return try {
            if (Build.VERSION.SDK_INT >= 30) {
                wifiManager.calculateSignalLevel(rssi)
            } else {
                WifiManager.calculateSignalLevel(rssi, 5)
            }
        } catch (_: Exception) {
            when {
                rssi >= -55 -> 4
                rssi >= -66 -> 3
                rssi >= -77 -> 2
                rssi >= -88 -> 1
                else -> 0
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun readSsid(caps: NetworkCapabilities?): String? {
        return try {
            val info = if (Build.VERSION.SDK_INT >= 29) {
                (caps?.transportInfo as? WifiInfo) ?: wifiManager.connectionInfo
            } else {
                wifiManager.connectionInfo
            } ?: return null
            val raw = info.ssid ?: return null
            val cleaned = raw.trim('"')
            if (cleaned.isBlank() || cleaned == "<unknown ssid>" || cleaned == "0x") null else cleaned
        } catch (_: Exception) {
            null
        }
    }

    private fun prefixToMask(prefix: Int): String {
        val mask = if (prefix <= 0) 0 else (-1 shl (32 - prefix))
        return listOf(
            mask ushr 24 and 0xff,
            mask ushr 16 and 0xff,
            mask ushr 8 and 0xff,
            mask and 0xff,
        ).joinToString(".")
    }

    companion object {
        fun testBypass(): Boolean {
            val fingerprint = android.os.Build.FINGERPRINT.orEmpty()
            return fingerprint.contains("robolectric", ignoreCase = true)
        }
    }
}
