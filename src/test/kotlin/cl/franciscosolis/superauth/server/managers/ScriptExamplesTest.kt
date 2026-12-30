package cl.franciscosolis.superauth.server.managers

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScriptExamplesTest {

    private val actions = EXAMPLE_SCRIPTS.flatMap { it.actions }.map { checkNotNull(parseAction(it)) { it } }

    @Test
    fun `show every phase for everyone, and all off`() {
        val shown = EXAMPLE_SCRIPTS.map { it.phase to it.on }.toSet()
        assertEquals(Phase.entries.flatMap { phase -> When.entries.map { phase to it } }.toSet(), shown)
        assertTrue(EXAMPLE_SCRIPTS.none { it.enabled })
        assertTrue(EXAMPLE_SCRIPTS.all { isScriptName(it.name) })
        assertEquals(EXAMPLE_SCRIPTS.size, EXAMPLE_SCRIPTS.map { it.name }.toSet().size)
    }

    @Test
    fun `use every kind of action, repeat and ask for a permission`() {
        // msg, cmd, teleport, server, wait, lastlocation and resourcepack.
        assertEquals(7, actions.map { it::class }.toSet().size)
        assertTrue(actions.filterIsInstance<Action.Command>().map { it.console }.toSet().size == 2)
        assertTrue(EXAMPLE_SCRIPTS.any { it.every > 0 })
        assertTrue(EXAMPLE_SCRIPTS.any { it.permission.isNotBlank() })
    }
}
