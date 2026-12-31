package cl.franciscosolis.superauth.spigot

import cl.franciscosolis.superauth.server.languages.Messages
import kotlin.test.Test
import kotlin.test.assertEquals
import net.kyori.adventure.text.minimessage.MiniMessage
import net.md_5.bungee.api.chat.ClickEvent

/** Spigot has no Adventure: what it is handed has to say the same. */
class ComponentsTest {

    @Test
    fun `colors become legacy codes`() {
        assertEquals("§cWrong §x§1§2§a§b§e§fPIN", MiniMessage.miniMessage().deserialize("<red>Wrong <#12abef>PIN").legacy())
    }

    @Test
    fun `clicks reach the chat of spigot`() {
        val message = MiniMessage.miniMessage().deserialize("<click:run_command:'/premium'>here</click>").bungee()
        val click = message.single().clickEvent
        assertEquals(ClickEvent.Action.RUN_COMMAND to "/premium", click.action to click.value)
    }

    @Test
    fun `tags of a value are not read`() {
        assertEquals("<red>x", Messages.parse("<name>", mapOf("name" to "<red>x")).legacy())
    }
}
