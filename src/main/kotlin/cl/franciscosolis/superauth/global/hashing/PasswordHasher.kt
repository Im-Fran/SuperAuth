package cl.franciscosolis.superauth.global.hashing

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PBKDF2 hashes of passwords and PINs, as `pbkdf2$iterations$salt$hash`.
 *
 * Slow on purpose: call it off the main thread. It does not replace limiting attempts, which is
 * what protects a 4 digit PIN.
 */
object PasswordHasher {

    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 600_000
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256

    private val random = SecureRandom()

    fun hash(password: String): String {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val encoder = Base64.getEncoder()
        return "pbkdf2\$$ITERATIONS\$${encoder.encodeToString(salt)}\$" +
            encoder.encodeToString(derive(password, salt, ITERATIONS))
    }

    /** `false` also when [stored] is not a hash made by [hash]. */
    fun verify(password: String, stored: String): Boolean {
        val parts = stored.split('$')
        if (parts.size != 4 || parts[0] != "pbkdf2") return false
        val iterations = parts[1].toIntOrNull()?.takeIf { it > 0 } ?: return false
        return runCatching {
            val decoder = Base64.getDecoder()
            MessageDigest.isEqual(derive(password, decoder.decode(parts[2]), iterations), decoder.decode(parts[3]))
        }.getOrDefault(false)
    }

    private fun derive(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
