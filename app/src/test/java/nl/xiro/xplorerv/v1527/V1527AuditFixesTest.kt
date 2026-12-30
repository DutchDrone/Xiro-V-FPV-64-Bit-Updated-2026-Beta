package nl.xiro.xplorerv.v1527

import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.net.CameraIdentityCache
import nl.xiro.xplorerv.net.CameraIdentityProbe
import nl.xiro.xplorerv.net.DroneNetworkPolicy
import nl.xiro.xplorerv.net.NetworkBindState
import nl.xiro.xplorerv.net.NetworkLinkView
import nl.xiro.xplorerv.net.NovatekIdentity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V1527AuditFixesTest {
    private val cameraIp = AppSettings.Defaults.CAMERA_IP
    private val fcIp = AppSettings.Defaults.FLIGHT_CONTROLLER_IP
    private val repeaterIp = AppSettings.Defaults.REPEATER_IP

    @Test
    fun homeLanWithDefaultRepeaterDoesNotConfirmWhenIdentityFails() {
        val home = homeLan()
        assertEquals("192.168.1.3", repeaterIp)
        assertFalse(
            DroneNetworkPolicy.confirms(home, cameraIp, fcIp, repeaterIp, cameraReachable = false),
        )
        assertEquals(
            NetworkBindState.CANDIDATE,
            DroneNetworkPolicy.decide(
                listOf(home),
                cameraIp,
                fcIp,
                repeaterIp,
                cameraReachable = false,
            ).state,
        )
    }

    @Test
    fun homeLanOn1921682WithDefaultFcDoesNotConfirm() {
        val home = NetworkLinkView(
            networkId = "home2",
            wifi = true,
            deviceIp = "192.168.2.20",
            prefixLength = 24,
            gateway = "192.168.2.1",
            routeDestinations = listOf("192.168.2.0/24", "0.0.0.0/0"),
        )
        assertEquals("192.168.2.254", fcIp)
        assertFalse(DroneNetworkPolicy.confirms(home, cameraIp, fcIp, repeaterIp))
        assertEquals(
            NetworkBindState.CANDIDATE,
            DroneNetworkPolicy.decide(listOf(home), cameraIp, fcIp, repeaterIp).state,
        )
        val fcHostRoute = home.copy(routeDestinations = listOf("192.168.2.254/32", "192.168.2.0/24"))
        assertFalse(DroneNetworkPolicy.confirms(fcHostRoute, cameraIp, fcIp, repeaterIp))
    }

    @Test
    fun htmlOrGenericHttp200DoesNotValidateAsCameraIdentity() {
        assertFalse(NovatekIdentity.isGenuineResponse(200, "<html><body>router</body></html>"))
        assertFalse(NovatekIdentity.isGenuineResponse(200, "OK"))
        assertFalse(NovatekIdentity.isGenuineResponse(200, "<Function><Cmd>3012</Cmd><Status>0</Status><String>OpenWrt</String></Function>"))
        assertFalse(
            NovatekIdentity.isGenuineResponse(
                200,
                "<Function><Cmd>3014</Cmd><Status>0</Status><String>UG3300_C_FW_4.9.1_150827_H</String></Function>",
            ),
        )
        assertTrue(
            NovatekIdentity.isGenuineResponse(
                200,
                """
                <?xml version="1.0" encoding="UTF-8" ?>
                <Function>
                <Cmd>3012</Cmd>
                <Status>0</Status>
                <String>UG3300_C_FW_4.9.1_150827_H</String>
                </Function>
                """.trimIndent(),
            ),
        )
        assertTrue(
            NovatekIdentity.isGenuineResponse(
                200,
                "<Function><Cmd>3012</Cmd><Status>0</Status><String>NT96655</String></Function>",
            ),
        )
    }

    @Test
    fun localFakeHttpServerHtmlOrGeneric200DoesNotConfirmHomeLan() {
        val html = FakeIdentityServer(body = "<html><body>NAS</body></html>", contentType = "text/html")
        val generic = FakeIdentityServer(body = "OK", contentType = "text/plain")
        try {
            html.start()
            generic.start()
            val htmlOk = CameraIdentityProbe.probe("127.0.0.1:${html.port}")
            val genericOk = CameraIdentityProbe.probe("127.0.0.1:${generic.port}")
            assertFalse(htmlOk)
            assertFalse(genericOk)
            val home = homeLan()
            assertFalse(DroneNetworkPolicy.confirms(home, cameraIp, fcIp, repeaterIp, cameraReachable = htmlOk))
            assertFalse(DroneNetworkPolicy.confirms(home, cameraIp, fcIp, repeaterIp, cameraReachable = genericOk))
            assertEquals(
                NetworkBindState.CANDIDATE,
                DroneNetworkPolicy.decide(listOf(home), cameraIp, fcIp, repeaterIp, cameraReachable = htmlOk).state,
            )
        } finally {
            html.stop()
            generic.stop()
        }
    }

    @Test
    fun genuineNovatek3012OnHomeLanConfirms() {
        val server = FakeIdentityServer(
            body = """
                <?xml version="1.0" encoding="UTF-8" ?>
                <Function>
                <Cmd>3012</Cmd>
                <Status>0</Status>
                <String>UG3300_C_FW_4.9.1_150827_H</String>
                </Function>
            """.trimIndent(),
            contentType = "text/xml",
        )
        try {
            server.start()
            val identityOk = CameraIdentityProbe.probe("127.0.0.1:${server.port}")
            assertTrue(identityOk)
            assertEquals(1, server.hits.get())
            assertTrue(server.lastPath.contains("cmd=3012"))
            assertFalse(server.lastPath.contains("cmd=3003"))
            assertFalse(server.lastPath.contains("cmd=3004"))
            val home = homeLan()
            assertTrue(
                DroneNetworkPolicy.confirms(
                    home,
                    cameraIp,
                    fcIp,
                    repeaterIp,
                    cameraReachable = identityOk,
                    cameraReachableNetworkId = "home",
                ),
            )
            val decision = DroneNetworkPolicy.decide(
                listOf(home),
                cameraIp,
                fcIp,
                repeaterIp,
                cameraReachable = identityOk,
                cameraReachableNetworkId = "home",
            )
            assertEquals(NetworkBindState.CONFIRMED, decision.state)
            assertEquals("home", decision.selectedId)
        } finally {
            server.stop()
        }
    }

    @Test
    fun twoFailedIdentityChecksDropConfirmation() {
        var now = 1_000L
        val cache = CameraIdentityCache(ttlMs = 10L, missLimit = 2, clock = { now })
        assertTrue(cache.evaluate("home", cameraIp) { true })
        now += 20L
        assertTrue(cache.evaluate("home", cameraIp) { false })
        assertEquals(1, cache.misses("home"))
        now += 20L
        assertFalse(cache.evaluate("home", cameraIp) { false })
        assertEquals(2, cache.misses("home"))
        val home = homeLan()
        assertFalse(
            DroneNetworkPolicy.confirms(
                home,
                cameraIp,
                fcIp,
                repeaterIp,
                cameraReachable = cache.confirmed("home"),
                cameraReachableNetworkId = "home",
            ),
        )
        assertEquals(
            NetworkBindState.CANDIDATE,
            DroneNetworkPolicy.decide(
                listOf(home),
                cameraIp,
                fcIp,
                repeaterIp,
                cameraReachable = cache.confirmed("home"),
                cameraReachableNetworkId = "home",
            ).state,
        )
    }

    @Test
    fun productionCallSitesPassTheSameDefaultsAsTheseTests() {
        val manager = readMain("java/nl/xiro/xplorerv/net/DroneNetworkManager.kt")
        val appVm = readMain("java/nl/xiro/xplorerv/ui/AppViewModel.kt")
        assertTrue(manager.contains("AppSettings.Defaults.CAMERA_IP"))
        assertTrue(manager.contains("AppSettings.Defaults.FLIGHT_CONTROLLER_IP"))
        assertTrue(manager.contains("AppSettings.Defaults.REPEATER_IP"))
        assertTrue(manager.contains("cameraIp,"))
        assertTrue(manager.contains("flightControllerIp,"))
        assertTrue(manager.contains("repeaterIp,"))
        assertTrue(manager.contains("DroneNetworkPolicy.decide("))
        assertTrue(manager.contains("probeCameraIdentity"))
        assertTrue(manager.contains("CameraIdentityProbe.fetch") || manager.contains("CameraIdentityProbe.probe"))
        assertFalse(manager.contains("socket.connect(java.net.InetSocketAddress(cameraIp, 80)"))
        assertTrue(appVm.contains("updateTargets(current.cameraIp, current.flightControllerIp, current.repeaterIp)"))
        assertEquals("192.168.1.254", AppSettings.Defaults.CAMERA_IP)
        assertEquals("192.168.2.254", AppSettings.Defaults.FLIGHT_CONTROLLER_IP)
        assertEquals("192.168.1.3", AppSettings.Defaults.REPEATER_IP)
        val policy = readMain("java/nl/xiro/xplorerv/net/DroneNetworkPolicy.kt")
        assertFalse(policy.contains("routeMentions(link, flightControllerIp)) return true"))
        assertFalse(policy.contains("routeMentions(link, repeaterIp)) return true"))
        val identity = readMain("java/nl/xiro/xplorerv/net/NovatekIdentity.kt")
        assertTrue(identity.contains("NovatekCommands.VERSION"))
        assertFalse(identity.contains("3003"))
        assertFalse(identity.contains("3004"))
        assertFalse(identity.contains("3010"))
    }

    private fun homeLan() = NetworkLinkView(
        networkId = "home",
        wifi = true,
        deviceIp = "192.168.1.20",
        prefixLength = 24,
        gateway = "192.168.1.1",
        routeDestinations = listOf("192.168.1.0/24", "0.0.0.0/0"),
    )

    private fun readMain(relative: String): String {
        val file = File("src/main/$relative").takeIf { it.exists() } ?: File("app/src/main/$relative")
        return file.readText()
    }
}

private class FakeIdentityServer(
    private val body: String,
    private val contentType: String,
) {
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val executor = Executors.newCachedThreadPool()
    val port: Int = server.localPort
    val hits = AtomicInteger(0)
    @Volatile var lastPath: String = ""

    fun start() {
        executor.execute {
            while (!server.isClosed) {
                val socket = try {
                    server.accept()
                } catch (_: Exception) {
                    break
                }
                executor.execute {
                    socket.use { client ->
                        val reader = client.getInputStream().bufferedReader()
                        val request = reader.readLine().orEmpty()
                        lastPath = request
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        hits.incrementAndGet()
                        val bytes = body.toByteArray(Charsets.UTF_8)
                        val headers = "HTTP/1.1 200 OK\r\nContent-Type: $contentType\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                        val out = client.getOutputStream()
                        out.write(headers.toByteArray())
                        out.write(bytes)
                        out.flush()
                    }
                }
            }
        }
    }

    fun stop() {
        runCatching { server.close() }
        executor.shutdownNow()
    }
}
