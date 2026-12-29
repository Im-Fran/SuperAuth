package cl.franciscosolis.superauth.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OwnerNameTest {

    @Test
    fun `only the last address of the account takes the name from who did not authenticate`() {
        assertTrue(mayEvict(holderAuthenticated = false, address = "a", lastIp = "a"))
        assertFalse(mayEvict(holderAuthenticated = true, address = "a", lastIp = "a"))
        assertFalse(mayEvict(holderAuthenticated = false, address = "b", lastIp = "a"))
        assertFalse(mayEvict(holderAuthenticated = false, address = "a", lastIp = null))
    }

    @Test
    fun `the ssl mode of the database can be written down`() {
        fun config(ssl: String) = mySqlConfig("db.example", 3306, "superauth", "user", "secret", ssl)
        assertEquals("verify-full", config("").sslMode)
        assertEquals("disable", config("Disable").sslMode)
    }
}
