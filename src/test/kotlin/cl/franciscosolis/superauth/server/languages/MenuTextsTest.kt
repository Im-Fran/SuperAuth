package cl.franciscosolis.superauth.server.languages

import cl.franciscosolis.superauth.server.guis.about
import cl.franciscosolis.superauth.server.guis.admin.TEXT_CATEGORIES
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** A key that a menu asks for and no language has would show as is in the game. */
class MenuTextsTest {

    private val written = File("src/server/kotlin").walk().filter { it.extension == "kt" }.joinToString("\n") { it.readText() }

    @Test
    fun `has every explanation and click the menus ask for`() {
        fun found(pattern: String) = Regex(pattern).findAll(written).map { it.groupValues[1] }.toSet()
        val asked = found(""""((?:about|editor\.about)[.-][a-z-]+)"""") +
            found("""hint\([^,()]+, "([a-z]+)"""").map { "click.$it" } +
            found("""hint\([^,()]+, "[a-z]+", "([a-z-]+)"""").map { "do.$it" } +
            // Built from a choice.
            listOf("island", "sanctuary", "crystal", "here", "off", "rebuild").map { "about.lobby-$it" } +
            listOf("on", "auto", "off").map { "about.attack-$it" } +
            listOf("premium", "cracked").map { "about.account-$it" } +
            listOf("msg", "server", "wait", "other").map { "about.add-$it" } +
            listOf("previous", "next").map { "about.$it" } +
            TEXT_CATEGORIES.map { "editor.about-${it.id}" }
        Messages.DEFAULTS.forEach { (language, texts) ->
            assertEquals(emptyList(), (asked - texts.keys).filterNot { it.endsWith("-") }.sorted(), "$language")
        }
    }

    // The client warns operators that such an item "might lead to command execution".
    @Test
    fun `uses no icon the client warns about`() {
        val warned = Regex("""Material\.([A-Z_]*(?:COMMAND_BLOCK|_SIGN|LECTERN|SPAWNER|JIGSAW|STRUCTURE_BLOCK|TEST_BLOCK))\b""")
        assertEquals(emptyList(), warned.findAll(written).map { it.groupValues[1] }.toList())
    }
}
