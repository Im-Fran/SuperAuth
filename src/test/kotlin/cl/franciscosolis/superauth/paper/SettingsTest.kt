package cl.franciscosolis.superauth.paper

import cl.franciscosolis.superauth.auth.looksLikeAuthCommand
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class SettingsTest {

    @Test
    fun `aliases are not taken for commands in chat`() {
        val names = chatGuardLabels(CommandName("register", listOf("r")), CommandName("Login", listOf("l")))

        assertEquals(setOf("register", "login"), names)
        assertFalse(looksLikeAuthCommand("r u there", names))
    }

    @Test
    fun `a misspelled blocked action blocks everything`() {
        assertEquals(setOf("chat", "movement") to emptyList(), parseBlockedActions(listOf("Chat", "movement")))
        assertEquals(Settings.BLOCKED_ACTIONS.toSet() to listOf("BLOCK_BREAK"), parseBlockedActions(listOf("chat", "BLOCK_BREAK")))
    }
}
