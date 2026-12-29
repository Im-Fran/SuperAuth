package cl.franciscosolis.superauth.paper

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

class ActionsTest {

    @Test
    fun `reads every kind of action`() {
        assertEquals(Action.Message("<green>Hi there"), parseAction("msg <green>Hi there"))
        assertEquals(Action.Command("spawn", console = false), parseAction("CMD /spawn"))
        assertEquals(Action.Command("give {player} bread", console = true), parseAction("console give {player} bread"))
        assertEquals(Action.Teleport("world", 1.5, 64.0, -2.0, 90f, 0f), parseAction("teleport world 1.5 64 -2 90"))
        assertEquals(Action.Server("lobby"), parseAction("server lobby"))
        assertEquals(Action.Wait(2.seconds), parseAction("wait 2"))
        assertEquals(Action.LastLocation, parseAction("lastlocation"))
        assertEquals(Action.ResourcePack("https://example.com/p.zip", null), parseAction("resourcepack https://example.com/p.zip"))
    }

    @Test
    fun `rejects what it cannot run`() {
        listOf("", "fly", "msg", "teleport world 1 2", "teleport world a b c", "wait soon", "wait -1", "resourcepack url nothex")
            .forEach { assertNull(parseAction(it), it) }
    }

    @Test
    fun `keeps what placeholders say out of the template`() {
        val (template, values) = resolve("Hi {Player}, rank %rank% {unknown}", mapOf("player" to "Fran")) { "<red>§cboss" }

        assertEquals("Hi {player}, rank {papi0} {unknown}", template)
        // Color codes go, and the tag stays as the text it is.
        assertEquals(mapOf("player" to "Fran", "papi0" to "<red>boss"), values)
        assertEquals("Hi Fran, rank <red>boss {unknown}", fill(template, values))
    }

    // TextModule.parse names its placeholders <so>, not {so}.
    @Test
    fun `turns the variables of a message into tags`() {
        assertEquals("<player> {unknown} <papi0>", asTags("{player} {unknown} {papi0}", mapOf("player" to "Fran", "papi0" to "x")))
    }
}
