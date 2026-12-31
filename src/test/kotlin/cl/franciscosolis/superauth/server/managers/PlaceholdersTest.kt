package cl.franciscosolis.superauth.server.managers

import cl.franciscosolis.superauth.global.users.AuthMethod
import cl.franciscosolis.superauth.server.memory.AuthState
import cl.franciscosolis.superauth.server.memory.Profile
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaceholdersTest {

    private val state = AuthState()
    private val id = UUID.randomUUID()
    private fun value(params: String) = placeholder(state, id, params)

    @Test
    fun `answers about the player from what is known in memory`() {
        assertEquals("no", value("authenticated"))
        assertEquals("", value("method"))

        state.profiles[id] = Profile(registered = true, AuthMethod.GUI, premium = false)
        state.authenticate(id)

        assertEquals(listOf("yes", "yes", "gui", "no"), listOf("authenticated", "registered", "method", "premium").map(::value))
        assertNull(value("password"))
        state.forget(id)
        assertEquals("no", value("registered"))
    }
}
