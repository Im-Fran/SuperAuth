package cl.franciscosolis.superauth.server.memory

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class VerifiedLoginsTest {

    private val logins = VerifiedLogins()
    private val mojang = UUID.randomUUID()
    private val offline = UUID.nameUUIDFromBytes("OfflinePlayer:Fran".toByteArray())

    @Test
    fun `gives a proof that works once, for the connection that carries it`() {
        val first = checkNotNull(logins.prove(mojang))
        val second = checkNotNull(logins.prove(mojang))

        assertNotEquals(first, second)
        assertEquals(mojang, logins.take(first))
        assertNull(logins.take(first))
        assertNull(logins.take("made-up"))
        assertNull(logins.take(null))
    }

    @Test
    fun `gives no proof for an offline UUID`() {
        assertNull(logins.prove(offline))
    }

    @Test
    fun `lets an unused proof expire`() {
        val time = TestTimeSource()
        val logins = VerifiedLogins(time)
        val proof = checkNotNull(logins.prove(mojang))
        time += 61.seconds
        assertNull(logins.take(proof))
    }

    @Test
    fun `binds an account only if its owner asked, once and from there`() {
        assertEquals(Binding.REFUSE, binding(null, mojang) { false })
        assertEquals(Binding.BIND, binding(null, mojang) { true })
        assertEquals(Binding.KEEP, binding(mojang, mojang) { false })
        assertEquals(Binding.REFUSE, binding(UUID.randomUUID(), mojang) { true })

        logins.asked("Fran", "203.0.113.7")
        assertFalse(logins.takeAsked("Fran", "198.51.100.9"))
        assertTrue(logins.takeAsked("fran", "203.0.113.7"))
        assertFalse(logins.takeAsked("Fran", "203.0.113.7"))
    }

    @Test
    fun `forgets a request that no login followed`() {
        val time = TestTimeSource()
        val logins = VerifiedLogins(time)
        logins.asked("Fran", "203.0.113.7")
        time += 61.seconds
        assertFalse(logins.takeAsked("Fran", "203.0.113.7"))
    }
}
