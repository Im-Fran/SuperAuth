package cl.franciscosolis.superauth.global

import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class SessionStoreTest {

    @TempDir
    lateinit var folder: File
    private var now = 1_000_000L

    private fun store(duration: Duration = 300.seconds) = SessionStore(testDatabase(folder), duration, clock = { now })

    @Test
    fun `is valid only for the same ip`() {
        val sessions = store()
        sessions.open("Fran", "a")

        assertTrue(sessions.isValid("fran", "a"))
        assertFalse(sessions.isValid("Fran", "b"))
    }

    @Test
    fun `expires`() {
        val sessions = store()
        sessions.open("Fran", "a")
        now += 300_000

        assertFalse(sessions.isValid("Fran", "a"))
    }

    @Test
    fun `closing ends every ip`() {
        val sessions = store()
        sessions.open("Fran", "a")
        sessions.open("Fran", "b")
        sessions.close("fran")

        assertFalse(sessions.isValid("Fran", "a"))
        assertFalse(sessions.isValid("Fran", "b"))
    }

    @Test
    fun `zero duration disables sessions`() {
        val sessions = store(Duration.ZERO)
        sessions.open("Fran", "a")

        assertFalse(sessions.isValid("Fran", "a"))
    }
}
