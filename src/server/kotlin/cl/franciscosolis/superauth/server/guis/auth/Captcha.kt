package cl.franciscosolis.superauth.server.guis.auth

import org.bukkit.map.MinecraftFont
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random
import kotlin.random.asKotlinRandom

const val CAPTCHA_LENGTH = 5

// Without the pairs that look alike once drawn: 0O, 1I, 2Z, 5S, 8B, GQ.
private const val LETTERS = "ACDEFHJKLMNPRTUVWXY34679"
private const val DIGITS = "0123456789"

enum class CaptchaResult { PASSED, WRONG, EXHAUSTED, NONE }

/** The code each player has to type. A mistake changes it. Thread-safe. */
class CaptchaChallenges(
    private val maxAttempts: Int,
    private val random: Random = java.security.SecureRandom().asKotlinRandom(),
) {

    private data class Challenge(val code: String, val alphabet: String, val failures: Int)

    private val challenges = ConcurrentHashMap<UUID, Challenge>()

    fun code(id: UUID): String? = challenges[id]?.code

    /** A new code for [id]; [digitsOnly] for who can only type digits. */
    fun start(id: UUID, digitsOnly: Boolean): String {
        val alphabet = if (digitsOnly) DIGITS else LETTERS
        val code = generate(alphabet)
        challenges[id] = Challenge(code, alphabet, 0)
        return code
    }

    fun answer(id: UUID, text: String): CaptchaResult {
        val challenge = challenges[id] ?: return CaptchaResult.NONE
        if (challenge.code.equals(text.trim(), ignoreCase = true)) {
            challenges.remove(id)
            return CaptchaResult.PASSED
        }
        val failures = challenge.failures + 1
        if (failures >= maxAttempts) {
            challenges.remove(id)
            return CaptchaResult.EXHAUSTED
        }
        challenges[id] = challenge.copy(code = generate(challenge.alphabet), failures = failures)
        return CaptchaResult.WRONG
    }

    fun forget(id: UUID) {
        challenges.remove(id)
    }

    private fun generate(alphabet: String) = String(CharArray(CAPTCHA_LENGTH) { alphabet[random.nextInt(alphabet.length)] })
}

/** The colors of [drawCaptcha]. */
enum class Ink { PAPER, TEXT, NOISE }

private const val SIZE = 128
private const val SCALE = 3

/** Paints [code] on a 128x128 map: big characters at uneven heights and slants, crossed by noise. */
fun drawCaptcha(code: String, random: Random, paint: (x: Int, y: Int, ink: Ink) -> Unit) {
    fun dot(x: Int, y: Int, ink: Ink) {
        if (x in 0 until SIZE && y in 0 until SIZE) paint(x, y, ink)
    }
    for (x in 0 until SIZE) for (y in 0 until SIZE) paint(x, y, Ink.PAPER)
    repeat(350) { dot(random.nextInt(SIZE), random.nextInt(SIZE), Ink.NOISE) }
    code.forEachIndexed { index, character ->
        val glyph = MinecraftFont.Font.getChar(character)!!
        val left = 4 + index * 24 + random.nextInt(3)
        val top = 35 + random.nextInt(35)
        val slant = random.nextInt(-1, 2)
        for (row in 0 until glyph.height) for (column in 0 until glyph.width) {
            if (!glyph.get(row, column)) continue
            for (dx in 0 until SCALE) for (dy in 0 until SCALE) {
                dot(left + column * SCALE + dx + slant * (row - 4) / 2, top + row * SCALE + dy, Ink.TEXT)
            }
        }
    }
    repeat(3) {
        val from = random.nextInt(30, 100)
        val to = random.nextInt(30, 100)
        for (x in 0 until SIZE) dot(x, from + (to - from) * x / SIZE, Ink.NOISE)
    }
}
