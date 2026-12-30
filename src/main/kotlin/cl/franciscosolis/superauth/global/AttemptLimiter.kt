package cl.franciscosolis.superauth.global

import cl.franciscosolis.simplecoreapi.modules.database.Database
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

data class Limits(
    val perIp: Int = 5,
    val ipLock: Duration = 15.minutes,
    val perAccount: Int = 20,
    val accountLock: Duration = 60.minutes,
)

/**
 * Password attempts, per account and IP and per account alone. An attempt is counted before the
 * password is checked, so that attempts made at once cannot pass the limit, and [succeed] takes it
 * back. A count is forgotten once its lock time passes without another attempt. Every call blocks.
 */
class AttemptLimiter(
    private val database: Database,
    private val limits: Limits,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    init {
        database.migrate(
            listOf(
                "CREATE TABLE IF NOT EXISTS superauth_attempts (name_key VARCHAR(16) NOT NULL, " +
                    "ip VARCHAR(45) NOT NULL, failures INTEGER NOT NULL, updated_at BIGINT NOT NULL, " +
                    "PRIMARY KEY (name_key, ip))",
            ),
            namespace = "superauth-attempts",
        )
    }

    /**
     * Counts an attempt of [name] from [ip]. Returns how long it is locked, or `null` if it may go on.
     * A [trusted] IP is not held back by what others tried on the account.
     */
    fun attempt(name: String, ip: String, trusted: Boolean = false): Duration? =
        count(name, ip, limits.perIp, limits.ipLock)
            ?: if (trusted) null else count(name, ACCOUNT, limits.perAccount, limits.accountLock)

    /** The attempt from [ip] had the right password. */
    fun succeed(name: String, ip: String, trusted: Boolean = false) {
        database.update("DELETE FROM superauth_attempts WHERE name_key = ? AND ip = ?", key(name), ip)
        // A trusted attempt was never counted for the account.
        if (trusted) return
        database.update(
            "UPDATE superauth_attempts SET failures = failures - 1 WHERE name_key = ? AND ip = ? AND failures > 0",
            key(name), ACCOUNT,
        )
    }

    private fun count(name: String, ip: String, max: Int, lock: Duration): Duration? {
        val now = clock()
        val expired = now - lock.inWholeMilliseconds
        // One statement checks the limit and counts, also between servers sharing the database.
        fun increment() = database.update(
            "UPDATE superauth_attempts SET failures = CASE WHEN updated_at <= ? THEN 1 ELSE failures + 1 END, " +
                "updated_at = ? WHERE name_key = ? AND ip = ? AND (failures < ? OR updated_at <= ?)",
            expired, now, key(name), ip, max, expired,
        ) > 0

        fun lockedUntil() = database.query(
            "SELECT updated_at FROM superauth_attempts WHERE name_key = ? AND ip = ?",
            key(name),
            ip,
        ) { it.getLong(1) + lock.inWholeMilliseconds }.firstOrNull()

        if (increment()) return null
        // Either there is no row yet or it is at the limit. Another thread may be inserting it right now.
        val inserted = runCatching {
            database.update("INSERT INTO superauth_attempts VALUES (?, ?, 1, ?)", key(name), ip, now)
        }
        if (inserted.isSuccess || increment()) return null
        val until = lockedUntil() ?: throw checkNotNull(inserted.exceptionOrNull())
        return (until - now).milliseconds
    }

    private fun key(name: String) = name.lowercase(Locale.ROOT)

    private companion object {
        const val ACCOUNT = "*"
    }
}
