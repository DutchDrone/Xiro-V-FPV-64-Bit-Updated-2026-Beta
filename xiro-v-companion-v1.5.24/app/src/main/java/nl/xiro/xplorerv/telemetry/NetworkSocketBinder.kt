package nl.xiro.xplorerv.telemetry

import nl.xiro.xplorerv.net.DroneNetworkManager
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.Socket

class NetworkSocketBinder(private val networkManager: DroneNetworkManager) : SocketBinder {
    override fun bindTcp(socket: Socket) {
        networkManager.refresh()
        networkManager.bindSocket(socket)
    }

    override fun bindUdp(socket: DatagramSocket) {
        networkManager.refresh()
        networkManager.bindSocket(socket)
    }

    override fun lookup(host: String): InetAddress {
        return networkManager.lookup(host).firstOrNull()
            ?: throw java.net.UnknownHostException(host)
    }
}
