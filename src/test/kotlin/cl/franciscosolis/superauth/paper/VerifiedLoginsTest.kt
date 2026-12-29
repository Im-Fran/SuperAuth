package cl.franciscosolis.superauth.paper

import java.net.InetAddress
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VerifiedLoginsTest {

    private val logins = VerifiedLogins()
    private val home = InetAddress.getByName("203.0.113.7")
    private val elsewhere = InetAddress.getByName("198.51.100.9")
    private val mojang = UUID.randomUUID()
    private val offline = UUID.nameUUIDFromBytes("OfflinePlayer:Fran".toByteArray())

    @Test
    fun `remembers who Mojang verified, once`() {
        assertEquals(mojang, logins.arrived("Fran", home, mojang))
        assertEquals(mojang, logins.take("fran", home))
        assertNull(logins.take("Fran", home))
    }

    @Test
    fun `is not verified by an offline UUID`() {
        assertNull(logins.arrived("Fran", home, offline))
        assertNull(logins.take("Fran", home))
    }

    @Test
    fun `forgets it when an unverified connection arrives from the same place, and only from it`() {
        logins.arrived("Fran", home, mojang)
        logins.arrived("Fran", elsewhere, offline)
        assertNull(logins.take("Fran", elsewhere))
        logins.arrived("Fran", home, offline)
        assertNull(logins.take("Fran", home))
    }
}
