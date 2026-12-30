package cl.franciscosolis.superauth.global.attack

import cl.franciscosolis.superauth.global.testDatabase
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class AttackModeStoreTest {

    private val folder = Files.createTempDirectory("attack").toFile()
    private val database = testDatabase(folder)
    private var now = 1_000L
    private val store = AttackModeStore(database) { now }

    @AfterTest
    fun tearDown() {
        database.close()
        folder.deleteRecursively()
    }

    @Test
    fun `remembers until when auto is active`() {
        assertFalse(store.isFlooded())
        store.flooded(10.minutes)
        store.flooded(10.minutes)
        assertTrue(store.isFlooded())
        now += 10.minutes.inWholeMilliseconds
        assertFalse(store.isFlooded())
    }
}
