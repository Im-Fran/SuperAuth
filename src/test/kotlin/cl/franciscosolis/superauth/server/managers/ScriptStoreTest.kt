package cl.franciscosolis.superauth.server.managers

import cl.franciscosolis.superauth.server.storage.save
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScriptStoreTest {

    private val root = Files.createTempDirectory("scripts").toFile()
    private val folder = root.resolve("scripts")
    private val warnings = mutableListOf<String>()

    @AfterTest
    fun clean() {
        root.deleteRecursively()
    }

    private fun store() = ScriptStore(folder) { warnings += it }

    private fun script(name: String = "hello", vararg actions: String) =
        Script(name, Phase.DURING, When.LOGIN, "vip.join", 15, true, actions.toList())

    @Test
    fun `leaves disabled examples the first time`() {
        assertEquals(EXAMPLE_SCRIPTS.sortedBy { it.name }, store().all())
        assertEquals(emptyList(), warnings)
    }

    @Test
    fun `reads back what it saved`() {
        val saved = script(actions = arrayOf("msg <green>Hi {player}: \"you\"", "wait 2"))
        store().save(saved)
        assertEquals(saved, store().get("hello"))
    }

    @Test
    fun `does not bring back a deleted script`() {
        val store = store()
        store.save(script())
        store.delete("hello")
        assertNull(store().get("hello"))
    }

    @Test
    fun `refuses a name that leaves the folder`() {
        listOf("../evil", "a/b", "", "A B", "x".repeat(33)).forEach {
            assertFalse(store().save(script(it)), it)
        }
        assertFalse(root.resolve("evil.yml").exists())
    }

    @Test
    fun `skips a broken file and warns`() {
        folder.mkdirs()
        folder.resolve("broken.yml").writeText("actions: [unclosed")
        folder.resolve("nophase.yml").writeText("phase: sometime\nactions: []\n")
        store().also { it.save(script()) }.reload()
        assertEquals(listOf("hello"), store().all().map { it.name })
        assertTrue(warnings.any { "broken" in it })
        assertTrue(warnings.any { "nophase" in it })
    }

    @Test
    fun `warns about lines that are not actions and keeps them`() {
        store().save(script(actions = arrayOf("fly away")))
        assertEquals(listOf("fly away"), store().get("hello")!!.actions)
        assertTrue(warnings.any { "fly away" in it })
    }

    @Test
    fun `only an operator changes what runs commands or has click buttons`() {
        val plain = script(actions = arrayOf("msg hi", "teleport world 0 0 0"))
        assertTrue(mayChange(false, null, plain))
        listOf("console op me", "cmd op me", "  CONSOLE op me", "msg <click:run_command:'/op me'>x</click>", "msg <CLICK:open_url:x>y")
            .forEach {
                val risky = script(actions = arrayOf(it))
                assertFalse(mayChange(false, null, risky), it)
                assertFalse(mayChange(false, risky, plain), it)
                assertFalse(mayChange(false, risky, null), it)
                assertTrue(mayChange(true, risky, risky), it)
            }
    }
}
