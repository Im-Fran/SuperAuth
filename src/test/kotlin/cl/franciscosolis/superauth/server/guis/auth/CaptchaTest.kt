package cl.franciscosolis.superauth.server.guis.auth

import java.util.UUID
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CaptchaTest {

    private val challenges = CaptchaChallenges(maxAttempts = 3, random = Random(1))
    private val id = UUID.randomUUID()

    @Test
    fun `gives five characters that are not mistaken for others`() {
        repeat(200) {
            val code = challenges.start(id, digitsOnly = false)
            assertEquals(5, code.length)
            assertTrue(code.none { it in "0O1I2Z5S8BGQ" }, code)
        }
        assertTrue(challenges.start(id, digitsOnly = true).all { it in '0'..'9' })
    }

    @Test
    fun `passes on the code in any case and forgets it`() {
        val code = challenges.start(id, digitsOnly = false)

        assertEquals(CaptchaResult.PASSED, challenges.answer(id, " ${code.lowercase()} "))
        assertNull(challenges.code(id))
        assertEquals(CaptchaResult.NONE, challenges.answer(id, code))
    }

    @Test
    fun `changes the code on a mistake and gives up on the third`() {
        val first = challenges.start(id, digitsOnly = false)

        assertEquals(CaptchaResult.WRONG, challenges.answer(id, "nope"))
        assertNotEquals(first, challenges.code(id))
        assertEquals(CaptchaResult.WRONG, challenges.answer(id, "nope"))
        assertEquals(CaptchaResult.EXHAUSTED, challenges.answer(id, "nope"))
        assertNull(challenges.code(id))
    }

    @Test
    fun `draws every character inside the map`() {
        val pixels = mutableSetOf<Pair<Int, Int>>()
        drawCaptcha("ACDEF", Random(1)) { x, y, _ -> pixels += x to y }

        assertTrue(pixels.all { (x, y) -> x in 0..127 && y in 0..127 })
        // A fifth of the width for each character.
        assertEquals((0..4).toSet(), pixels.map { it.first * 5 / 128 }.toSet())
    }
}
