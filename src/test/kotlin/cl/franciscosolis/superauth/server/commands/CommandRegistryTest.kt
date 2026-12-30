package cl.franciscosolis.superauth.server.commands

import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class CommandRegistryTest {

    private val server = MockBukkit.mock()
    private val created = mutableListOf<Command>()
    private val removed = mutableListOf<String>()
    private val registry = CommandRegistry({ name, aliases, _, execute ->
        object : Command(name, "", "", aliases) {
            override fun execute(sender: CommandSender, label: String, args: Array<String>): Boolean {
                execute(sender, args)
                return true
            }
        }.also(created::add)
    }, removed::add)

    @AfterTest
    fun tearDown() = MockBukkit.unmock()

    @Test
    fun `registers again only what changed, with the newest handler`() {
        val ran = mutableListOf<String>()
        val first = registry.register("login", listOf("l")) { _, _ -> ran += "old" }
        val same = registry.register("login", listOf("l")) { _, _ -> ran += "new" }
        same.execute(server.consoleSender, "login", emptyArray())

        assertSame(first, same)
        assertEquals(listOf("new"), ran)
        assertNotSame(first, registry.register("login", listOf("l", "in")) { _, _ -> })

        registry.unregister("login")
        registry.register("login", listOf("l", "in")) { _, _ -> }
        assertEquals(3, created.size)
        assertEquals(listOf("login"), removed)
    }
}
