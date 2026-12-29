package cl.franciscosolis.superauth.paper

import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import java.nio.file.Files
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

    @BeforeTest
    fun setUp() {
        server = MockBukkit.mock()
    }

    @AfterTest
    fun tearDown() {
        MockBukkit.unmock()
        folder.deleteRecursively()
    }

    @Test
    fun `takes operator away until it is given back`() {
        val owner = server.addPlayer("Owner").apply { isOp = true }
        val guard = OpGuard(file)

        guard.suspend(owner)
        assertFalse(owner.isOp)
        assertTrue(guard.isSuspended(owner.uniqueId))
        assertEquals(listOf("Owner"), guard.names())

        guard.restore(owner)
        assertTrue(owner.isOp)
        assertFalse(guard.isSuspended(owner.uniqueId))
    }

    @Test
    fun `gives nothing to who was not an operator`() {
        val steve = server.addPlayer("Steve")
        val guard = OpGuard(file)
        guard.suspend(steve)
        guard.restore(steve)
        assertFalse(steve.isOp)
    }

    @Test
    fun `remembers across a crash`() {
        val owner = server.addPlayer("Owner").apply { isOp = true }
        OpGuard(file).suspend(owner)

        OpGuard(file).restoreAll()

        assertTrue(owner.isOp)
        assertEquals(emptyList(), OpGuard(file).names())
    }

    @Test
    fun `still protects the account of a suspended operator`() {
        val helper = server.addPlayer("Helper")
        val owner = server.addPlayer("Owner").apply { isOp = true }
        val guard = OpGuard(file).also { it.suspend(owner) }
        owner.disconnect()

        assertTrue(isProtectedFrom(helper, "owner", guard.names()))
    }
}
