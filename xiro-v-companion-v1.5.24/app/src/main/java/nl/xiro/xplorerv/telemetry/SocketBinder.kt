package nl.xiro.xplorerv.telemetry

import java.net.DatagramSocket
import java.net.InetAddress
import java.net.Socket

interface SocketBinder {
    fun bindTcp(socket: Socket)
    fun bindUdp(socket: DatagramSocket)
    fun lookup(host: String): InetAddress

    object Default : SocketBinder {
        override fun bindTcp(socket: Socket) = Unit
        override fun bindUdp(socket: DatagramSocket) = Unit
        override fun lookup(host: String): InetAddress = InetAddress.getByName(host)
    }
}
