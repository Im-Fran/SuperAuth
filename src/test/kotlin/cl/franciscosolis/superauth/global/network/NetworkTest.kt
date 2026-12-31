package cl.franciscosolis.superauth.global.network

import cl.franciscosolis.superauth.global.testDatabase
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class NetworkTest {

    @TempDir
    lateinit var folder: File

    private var now = 0L

    @Test
    fun `a pass counts once, for its player and address`() {
        testDatabase(folder).use { database ->
            val passes = Passes(database) { now }
            passes.issue("Alice", "1.2.3.4")
            assertFalse(passes.consume("Alice", "5.6.7.8"))
            assertFalse(passes.consume("Bob", "1.2.3.4"))
            assertTrue(passes.consume("alice", "1.2.3.4"))
            assertFalse(passes.consume("Alice", "1.2.3.4"))
        }
    }

    @Test
    fun `a pass expires`() {
        testDatabase(folder).use { database ->
            val passes = Passes(database) { now }
            passes.issue("Alice", "1.2.3.4")
            now = 15_000
            assertFalse(passes.consume("Alice", "1.2.3.4"))
        }
    }

    @Test
    fun `shares values and changes the revision`() {
        testDatabase(folder).use { database ->
            val shared = Shared(database)
            assertNull(shared.revision())
            shared.put(mapOf("a" to "1", "b" to "2"))
            val first = shared.revision()
            shared.put(mapOf("a" to "3"))
            assertNotEquals(first, shared.revision())
            assertEquals(mapOf("a" to "3", "b" to "2"), shared.all())
        }
    }

    @Test
    fun `takes what is shared when starting, and shares what nobody has`() {
        val (share, take) = merge(mapOf("a" to "mine", "new" to "x"), null, mapOf("a" to "theirs"))
        assertEquals(mapOf("new" to "x"), share)
        assertEquals(mapOf("a" to "theirs"), take)
    }

    @Test
    fun `shares what changed here and takes what changed there`() {
        val known = mapOf("a" to "1", "b" to "1", "c" to "1")
        val (share, take) = merge(mapOf("a" to "2", "b" to "1", "c" to "2"), known, mapOf("a" to "1", "b" to "3", "c" to "3"))
        assertEquals(mapOf("a" to "2", "c" to "2"), share)
        assertEquals(mapOf("b" to "3"), take)
    }
}
