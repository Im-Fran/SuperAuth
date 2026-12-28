package cl.franciscosolis.superauth.auth

import kotlin.time.Duration

sealed interface AuthResult {
    data object Success : AuthResult
    data object WrongPassword : AuthResult
    data object NotRegistered : AuthResult
    data object AlreadyRegistered : AuthResult
    data object Mismatch : AuthResult
    data object BadLength : AuthResult
    data class Locked(val remaining: Duration) : AuthResult
}

/** What a player can do with their account. Every call blocks. */
class AuthService(
    private val users: UserRepository,
    private val attempts: AttemptLimiter,
    private val sessions: SessionStore,
    private val passwordLength: IntRange = 8..64,
) {

    fun find(name: String): User? = users.find(name)

    fun register(name: String, password: String, confirmation: String, ip: String): AuthResult {
        if (users.find(name) != null) return AuthResult.AlreadyRegistered
        if (password != confirmation) return AuthResult.Mismatch
        if (password.length !in passwordLength) return AuthResult.BadLength
        users.save(User(name, PasswordHasher.hash(password), AuthMethod.COMMANDS, lastIp = ip))
        sessions.open(name, ip)
        return AuthResult.Success
    }

    fun login(name: String, password: String, ip: String): AuthResult {
        val user = users.find(name) ?: return AuthResult.NotRegistered
        check(user, password, ip)?.let { return it }
        users.save(user.copy(lastIp = ip))
        sessions.open(name, ip)
        return AuthResult.Success
    }

    fun changePassword(name: String, current: String, new: String, ip: String): AuthResult {
        val user = users.find(name) ?: return AuthResult.NotRegistered
        check(user, current, ip)?.let { return it }
        if (new.length !in passwordLength) return AuthResult.BadLength
        users.save(user.copy(passwordHash = PasswordHasher.hash(new)))
        sessions.close(name)
        return AuthResult.Success
    }

    /** Whether [name] may come back from [ip] without its password. */
    fun resume(name: String, ip: String): Boolean = users.find(name) != null && sessions.isValid(name, ip)

    /** Starts the session of a player who leaves while authenticated. */
    fun disconnect(name: String, ip: String) = sessions.open(name, ip)

    /** `null` if [password] is right and [ip] may try it. */
    private fun check(user: User, password: String, ip: String): AuthResult? {
        attempts.lockedFor(user.name, ip)?.let { return AuthResult.Locked(it) }
        if (!PasswordHasher.verify(password, user.passwordHash)) {
            attempts.fail(user.name, ip)
            return attempts.lockedFor(user.name, ip)?.let { AuthResult.Locked(it) } ?: AuthResult.WrongPassword
        }
        attempts.succeed(user.name, ip)
        return null
    }
}
