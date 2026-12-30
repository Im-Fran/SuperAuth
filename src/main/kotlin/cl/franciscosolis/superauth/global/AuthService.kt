package cl.franciscosolis.superauth.global

import cl.franciscosolis.superauth.global.hashing.PasswordHasher
import cl.franciscosolis.superauth.global.users.AuthMethod
import cl.franciscosolis.superauth.global.users.User
import cl.franciscosolis.superauth.global.users.UserRepository
import kotlin.time.Duration

sealed interface AuthResult {
    data object Success : AuthResult
    data object WrongPassword : AuthResult
    data object NotRegistered : AuthResult
    data object AlreadyRegistered : AuthResult
    data object Mismatch : AuthResult
    data object BadLength : AuthResult
    data object NotAPin : AuthResult
    data class Locked(val remaining: Duration) : AuthResult
}

const val PIN_LENGTH = 4

fun isPin(text: String): Boolean = text.length == PIN_LENGTH && text.all { it in '0'..'9' }

/** What a player can do with their account. Every call blocks. */
class AuthService(
    private val users: UserRepository,
    private val attempts: AttemptLimiter,
    private val sessions: SessionStore,
    private val passwordLength: IntRange = 8..64,
) {

    fun find(name: String): User? = users.find(name)

    fun users(): List<User> = users.all()

    fun markStaff(name: String) = users.markStaff(name)

    fun recordPlaytime(name: String, playtime: Duration) = users.recordPlaytime(name, playtime)

    fun register(
        name: String,
        password: String,
        confirmation: String,
        ip: String,
        method: AuthMethod = AuthMethod.COMMANDS,
    ): AuthResult {
        if (users.find(name) != null) return AuthResult.AlreadyRegistered
        if (password != confirmation) return AuthResult.Mismatch
        reject(method, password)?.let { return it }
        val user = User(name, PasswordHasher.hash(password), method, lastIp = ip)
        if (!users.create(user)) return AuthResult.AlreadyRegistered
        sessions.open(name, ip)
        return AuthResult.Success
    }

    fun login(name: String, password: String, ip: String): AuthResult {
        val user = users.find(name) ?: return AuthResult.NotRegistered
        check(user, password, ip)?.let { return it }
        // The password may have changed while this one was being checked.
        if (!users.updateLastIp(name, user.passwordHash, ip)) return AuthResult.WrongPassword
        sessions.open(name, ip)
        if (users.find(name)?.passwordHash != user.passwordHash) {
            sessions.close(name)
            return AuthResult.WrongPassword
        }
        return AuthResult.Success
    }

    fun changePassword(name: String, current: String, new: String, ip: String): AuthResult {
        val user = users.find(name) ?: return AuthResult.NotRegistered
        check(user, current, ip)?.let { return it }
        reject(user.method, new)?.let { return it }
        if (!users.updatePassword(name, user.passwordHash, PasswordHasher.hash(new))) return AuthResult.WrongPassword
        sessions.close(name)
        return AuthResult.Success
    }

    /** For an administrator: without the current password. Ends the sessions of [name]. */
    fun setPassword(name: String, new: String): AuthResult {
        val user = users.find(name) ?: return AuthResult.NotRegistered
        reject(user.method, new)?.let { return it }
        if (!users.updatePassword(name, user.passwordHash, PasswordHasher.hash(new))) return AuthResult.WrongPassword
        sessions.close(name)
        return AuthResult.Success
    }

    /** Whether [name] may come back from [ip] without its password. */
    fun resume(name: String, ip: String): Boolean = users.find(name) != null && sessions.isValid(name, ip)

    /** Renews the session of a player who leaves while authenticated, unless it was ended meanwhile. */
    fun disconnect(name: String, ip: String) = sessions.renew(name, ip)

    /** Why [secret] cannot be the password of an account that uses [method], or `null`. */
    private fun reject(method: AuthMethod, secret: String): AuthResult? = when {
        method == AuthMethod.GUI -> AuthResult.NotAPin.takeUnless { isPin(secret) }
        secret.length !in passwordLength -> AuthResult.BadLength
        else -> null
    }

    /** `null` if [password] is right and [ip] may try it. */
    private fun check(user: User, password: String, ip: String): AuthResult? {
        val trusted = ip == user.lastIp
        attempts.attempt(user.name, ip, trusted)?.let { return AuthResult.Locked(it) }
        if (!PasswordHasher.verify(password, user.passwordHash)) return AuthResult.WrongPassword
        attempts.succeed(user.name, ip, trusted)
        return null
    }
}
