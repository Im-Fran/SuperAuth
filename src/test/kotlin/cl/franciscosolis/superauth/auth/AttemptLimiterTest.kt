package cl.franciscosolis.superauth.auth

import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

class AttemptLimiterTest {

    @TempDir
    lateinit var folder: File
    private var now = 1_000_000L
    private lateinit var limiter: AttemptLimiter

    private fun create() = AttemptLimiter(testDatabase(folder), Limits(), clock = { now })

    @BeforeTest
    fun setUp() {
        limiter = create()
    }

    @Test
    fun `locks an ip after five failures`() {
        repeat(4) { limiter.fail("Fran", "a") }
        assertNull(limiter.lockedFor("Fran", "a"))
        limiter.fail("Fran", "a")

        assertEquals(15.minutes, limiter.lockedFor("Fran", "a"))
        assertNull(limiter.lockedFor("fran", "b"))
    }

    @Test
    fun `lock expires and the count starts over`() {
        repeat(5) { limiter.fail("Fran", "a") }
        now += 15.minutes.inWholeMilliseconds
        assertNull(limiter.lockedFor("Fran", "a"))
        limiter.fail("Fran", "a")

        assertNull(limiter.lockedFor("Fran", "a"))
    }

    @Test
    fun `locks the account after twenty failures from any ip`() {
        repeat(20) { limiter.fail("Fran", "ip$it") }

        assertEquals(60.minutes, limiter.lockedFor("Fran", "new"))
    }

    @Test
    fun `success clears that ip only`() {
        repeat(4) { limiter.fail("Fran", "a") }
        limiter.succeed("Fran", "a")
        repeat(4) { limiter.fail("Fran", "a") }

        assertNull(limiter.lockedFor("Fran", "a"))
    }

    @Test
    fun `survives a restart`() {
        repeat(5) { limiter.fail("Fran", "a") }

        assertEquals(15.minutes, create().lockedFor("Fran", "a"))
    }
}
