package cl.franciscosolis.superauth.global.vpnblocker

import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds

class AntiVpnTest {

    private var status = 200
    private var body = """{"listed":true,"categories":["tor","hosting"]}"""
    private var delay = 0L
    private val requests = mutableListOf<String>()
    private val warnings = mutableListOf<String>()

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = Executors.newCachedThreadPool()
        createContext("/api/v1/check") { exchange ->
            requests += "${exchange.requestMethod} ${exchange.requestBody.readBytes().decodeToString()}"
            Thread.sleep(delay)
            val bytes = body.toByteArray()
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        start()
    }

    private val url = "http://127.0.0.1:${server.address.port}/"
    private val public = InetAddress.getByName("203.0.113.7")

    @AfterTest
    fun stop() = server.stop(0)

    private fun antiVpn(url: String = this.url, cacheTime: Duration = 1.hours) =
        AntiVpn(url, listOf("Tor", "proxy", "vpn"), 500.milliseconds, cacheTime) { warnings += it }

    private fun AntiVpn.check(address: InetAddress = public) = blocks(address).join()

    @Test
    fun `blocks an address in a blocked category`() {
        assertTrue(antiVpn().check())
        assertEquals(listOf("""POST {"ip":"203.0.113.7"}"""), requests)
    }

    @Test
    fun `lets in an address that is only hosting`() {
        body = """{"listed":true,"categories":["hosting"]}"""
        assertFalse(antiVpn().check())
    }

    @Test
    fun `asks once per address`() {
        val antiVpn = antiVpn()
        repeat(3) { assertTrue(antiVpn.check()) }
        assertEquals(1, requests.size)
    }

    @Test
    fun `lets in without an answer of 200 and asks again next time`() {
        status = 429
        val antiVpn = antiVpn()
        assertFalse(antiVpn.check())
        status = 200
        assertTrue(antiVpn.check())
    }

    @Test
    fun `keeps to the last answer when asking again fails`() {
        val antiVpn = antiVpn(cacheTime = Duration.ZERO)
        assertTrue(antiVpn.check())
        status = 429
        assertTrue(antiVpn.check())
        status = 200
        body = """{"categories":[]}"""
        assertFalse(antiVpn.check())
        assertEquals(3, requests.size)
    }

    @Test
    fun `asks once for connections that arrive together`() {
        delay = 200
        val antiVpn = antiVpn()
        val checks = List(5) { antiVpn.blocks(public) }
        assertTrue(checks.all { it.join() })
        assertEquals(1, requests.size)
    }

    @Test
    fun `lets in on an answer that is not the expected one`() {
        val antiVpn = antiVpn()
        listOf("<html>", "{}", """{"categories":"tor"}""").forEach {
            body = it
            assertFalse(antiVpn.check(), it)
        }
        assertEquals(3, requests.size)
    }

    @Test
    fun `lets in when the service takes too long`() {
        delay = 2000
        assertFalse(antiVpn().check())
    }

    @Test
    fun `lets in with a URL that is not one`() {
        assertFalse(antiVpn("relaysniff.example").check())
        assertFalse(antiVpn("").check())
    }

    @Test
    fun `warns about failures once, without the address`() {
        status = 503
        val antiVpn = antiVpn()
        repeat(3) { antiVpn.check() }
        assertEquals(1, warnings.size)
        assertFalse("203.0.113.7" in warnings.single())
    }

    @Test
    fun `does not ask about local addresses`() {
        val antiVpn = antiVpn()
        listOf("127.0.0.1", "::1", "10.0.0.2", "192.168.1.5", "172.16.0.1", "169.254.1.1", "fd00::1").forEach {
            assertFalse(antiVpn.check(InetAddress.getByName(it)), it)
        }
        assertEquals(emptyList(), requests)
    }
}
