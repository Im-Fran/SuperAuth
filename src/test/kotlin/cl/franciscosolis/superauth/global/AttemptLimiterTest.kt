package cl.franciscosolis.superauth.global

import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.Executors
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

    private fun fail(ip: String, times: Int = 1) = repeat(times) { limiter.attempt("Fran", ip) }

    @Test
    fun `allows five attempts per ip`() {
        repeat(5) { assertNull(limiter.attempt("Fran", "a")) }

        assertEquals(15.minutes, limiter.attempt("fran", "a"))
        assertNull(limiter.attempt("fran", "b"))
    }

    @Test
    fun `attempts made at once cannot pass the limit`() {
        val pool = Executors.newFixedThreadPool(10)
        val allowed = (1..30).map { pool.submit<Boolean> { limiter.attempt("Fran", "a") == null } }.count { it.get() }
        pool.shutdown()

        assertEquals(5, allowed)
    }

    @Test
    fun `lock expires and the count starts over`() {
        fail("a", 5)
        now += 15.minutes.inWholeMilliseconds

        repeat(5) { assertNull(limiter.attempt("Fran", "a")) }
    }

    @Test
    fun `locks the account after twenty attempts from any ip, except a trusted one`() {
        repeat(20) { fail("ip$it") }

        assertEquals(60.minutes, limiter.attempt("Fran", "new"))
        assertNull(limiter.attempt("Fran", "home", trusted = true))
    }

    @Test
    fun `success clears that ip and does not count for the account`() {
        fail("a", 4)
        limiter.succeed("Fran", "a")
        repeat(4) { assertNull(limiter.attempt("Fran", "a")) }
        // 3 from before the success and 4 after: 13 more reach the limit of 20.
        repeat(13) { assertNull(limiter.attempt("Fran", "ip$it")) }

        assertEquals(60.minutes, limiter.attempt("Fran", "new"))
    }

    @Test
    fun `survives a restart`() {
        fail("a", 5)

        assertEquals(15.minutes, create().attempt("Fran", "a"))
    }
}
