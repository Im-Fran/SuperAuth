package cl.franciscosolis.superauth.paper

import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsTest {

    @Test
    fun `a misspelled blocked action blocks everything`() {
        assertEquals(setOf("chat", "movement") to emptyList(), parseBlockedActions(listOf("Chat", "movement")))
        assertEquals(Settings.BLOCKED_ACTIONS.toSet() to listOf("BLOCK_BREAK"), parseBlockedActions(listOf("chat", "BLOCK_BREAK")))
    }
}
