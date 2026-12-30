package cl.franciscosolis.superauth.server.memory

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AuthStateTest {

    private val state = AuthState()
    private val id = UUID.randomUUID()

    @Test
    fun `allows one operation at a time`() {
        assertTrue(state.begin(id))
        assertFalse(state.begin(id))
        state.end(id)
        assertTrue(state.begin(id))
    }

    @Test
    fun `forgets everything about a player`() {
        state.authenticate(id)
        state.begin(id)
        state.forget(id)

        assertFalse(state.isAuthenticated(id))
        assertTrue(state.begin(id))
    }

    @Test
    fun `a captcha is passed until they leave`() {
        assertFalse(state.captchaPassed(id))
        state.passCaptcha(id)
        assertTrue(state.captchaPassed(id))
        state.forget(id)
        assertFalse(state.captchaPassed(id))
    }

    @Test
    fun `drops the timers of an earlier welcome`() {
        val state = AuthState()
        val id = java.util.UUID.randomUUID()
        val first = state.newTurn(id)
        state.forget(id)
        val second = state.newTurn(id)

        assertFalse(state.isTurn(id, first))
        assertTrue(state.isTurn(id, second))
        state.forget(id)
        assertFalse(state.isTurn(id, second))
    }
}
