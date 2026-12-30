package cl.franciscosolis.superauth.global

import java.net.InetAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OwnerNameTest {

    private val address = InetAddress.getByName("203.0.113.7")

    @Test
    fun `only the last address of the account takes the name from who did not authenticate`() {
        assertTrue(mayEvict(holderAuthenticated = false, address = address, lastIp = "203.0.113.7"))
        assertFalse(mayEvict(holderAuthenticated = true, address = address, lastIp = "203.0.113.7"))
        assertFalse(mayEvict(holderAuthenticated = false, address = address, lastIp = "203.0.113.8"))
        assertFalse(mayEvict(holderAuthenticated = false, address = address, lastIp = null))
    }

    @Test
    fun `a local address, which every player may share, takes no name`() {
        val local = InetAddress.getByName("127.0.0.1")
        assertFalse(mayEvict(holderAuthenticated = false, address = local, lastIp = local.hostAddress))
    }

    @Test
    fun `the ssl mode of the database can be written down`() {
        fun config(ssl: String) = mySqlConfig("db.example", 3306, "superauth", "user", "secret", ssl)
        assertEquals("verify-full", config("").sslMode)
        assertEquals("disable", config("Disable").sslMode)
    }
}
