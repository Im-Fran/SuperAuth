package cl.franciscosolis.superauth.server.managers

import org.bukkit.Bukkit
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import java.nio.file.Files
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpGuardTest {

    private lateinit var server: ServerMock
    private val folder = Files.createTempDirectory("ops").toFile()
    private val file = folder.resolve("suspended-ops.txt")
    private val warnings = mutableListOf<String>()

    private var entry: OpEntry? = OpEntry(level = 1, bypassesLimit = true)
    private var broken = false
    private val given = mutableListOf<Pair<String, OpEntry>>()
    private val ops = object : OpList {
        override fun entry(id: UUID) = entry
        override fun give(id: UUID, name: String, entry: OpEntry) {
            check(!broken)
            given += name to entry
            Bukkit.getOfflinePlayer(id).isOp = true
        }
    }

    @BeforeTest
    fun setUp() {
        server = MockBukkit.mock()
    }

    @AfterTest
    fun tearDown() {
        MockBukkit.unmock()
        folder.deleteRecursively()
    }

    private fun guard() = OpGuard(file, ops) { warnings += it }

    private fun owner() = server.addPlayer("Owner").apply { isOp = true }

    @Test
    fun `takes operator away and gives back the same kind`() {
        val owner = owner()
        val guard = guard()

        guard.suspend(owner)
        assertFalse(owner.isOp)
        assertTrue(guard.isSuspended(owner.uniqueId))
        assertEquals(listOf("Owner"), guard.names())

        guard.restore(owner)
        assertTrue(owner.isOp)
        assertEquals(listOf("Owner" to OpEntry(1, true)), given)
        assertFalse(guard.isSuspended(owner.uniqueId))
    }

    @Test
    fun `gives nothing to who was not an operator`() {
        val steve = server.addPlayer("Steve")
        val guard = guard()
        guard.suspend(steve)
        guard.restore(steve)
        assertFalse(steve.isOp)
    }

    @Test
    fun `remembers across a crash`() {
        val owner = owner()
        guard().suspend(owner)

        guard().restoreAll()

        assertTrue(owner.isOp)
        assertEquals(listOf("Owner" to OpEntry(1, true)), given)
        assertEquals(emptyList(), guard().names())
    }

    @Test
    fun `does not give back what was taken on purpose meanwhile`() {
        val owner = owner()
        val guard = guard().also { it.suspend(owner) }

        guard.revoke("owner")
        guard.restore(owner)
        guard.restoreAll()

        assertFalse(owner.isOp)
    }

    @Test
    fun `a selector revokes everyone`() {
        val owner = owner()
        val guard = guard().also { it.suspend(owner) }
        guard.revoke("@a")
        assertEquals(emptyList(), guard.names())
    }

    @Test
    fun `sees a deop however it is run`() {
        fun revoked(line: String): Boolean {
            val guard = guard().also { it.suspend(owner()) }
            val plugin = MockBukkit.createMockPlugin()
            server.pluginManager.registerEvents(OpRevocations(guard), plugin)
            server.pluginManager.callEvent(org.bukkit.event.server.RemoteServerCommandEvent(server.consoleSender, line))
            org.bukkit.event.HandlerList.unregisterAll(plugin)
            return guard.names().isEmpty()
        }
        listOf("deop Owner", "/minecraft:deop Owner", "execute run deop Owner", "execute as @a run minecraft:deop Owner")
            .forEach { assertTrue(revoked(it), it) }
        listOf("say deop Owner", "deop Steve", "op Owner").forEach { assertFalse(revoked(it), it) }
    }

    @Test
    fun `leaves alone who was made operator again meanwhile`() {
        val owner = owner()
        val guard = guard().also { it.suspend(owner) }
        owner.isOp = true
        guard.restore(owner)
        assertEquals(emptyList(), given)
    }

    @Test
    fun `rather than give a level it does not know, gives none`() {
        val owner = owner()
        entry = null
        val guard = guard().also { it.suspend(owner) }
        guard.restore(owner)
        assertFalse(owner.isOp)
        assertTrue(warnings.any { "/op Owner" in it })

        owner.isOp = true
        entry = OpEntry(2, false)
        broken = true
        guard.suspend(owner)
        guard.restore(owner)
        assertFalse(owner.isOp)
        assertEquals(2, warnings.count { "/op Owner" in it })
    }

    @Test
    fun `reads the entry of ops json`() {
        val id = UUID.randomUUID()
        val json = folder.resolve("ops.json")
        json.writeText("""[{"uuid":"$id","name":"Owner","level":2,"bypassesPlayerLimit":true}]""")
        assertEquals(OpEntry(2, true), readOpEntry(json, id))
        assertEquals(null, readOpEntry(json, UUID.randomUUID()))
        assertEquals(null, readOpEntry(folder.resolve("none.json"), id))
    }

    @Test
    fun `still protects the account of a suspended operator`() {
        val helper = server.addPlayer("Helper")
        val owner = owner()
        val guard = guard().also { it.suspend(owner) }
        owner.disconnect()

        assertTrue(isProtectedFrom(helper, "owner", guard.names()))
    }
}
