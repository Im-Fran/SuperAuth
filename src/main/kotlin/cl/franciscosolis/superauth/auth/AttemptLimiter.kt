package cl.franciscosolis.superauth.auth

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
 * Failed password attempts, per account and IP and per account alone. A count is forgotten once its
 * lock time passes without another failure. Every call blocks.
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

    /** How long [name] stays locked for [ip], or `null` if it may try. */
    fun lockedFor(name: String, ip: String): Duration? = listOfNotNull(
        remaining(name, ip, limits.perIp, limits.ipLock),
        remaining(name, ACCOUNT, limits.perAccount, limits.accountLock),
    ).maxOrNull()

    fun fail(name: String, ip: String) {
        count(name, ip, limits.ipLock)
        count(name, ACCOUNT, limits.accountLock)
    }

    fun succeed(name: String, ip: String) {
        database.update("DELETE FROM superauth_attempts WHERE name_key = ? AND ip = ?", key(name), ip)
    }

    private fun remaining(name: String, ip: String, max: Int, lock: Duration): Duration? = database.query(
        "SELECT failures, updated_at FROM superauth_attempts WHERE name_key = ? AND ip = ?",
        key(name),
        ip,
    ) { it.getInt(1) to it.getLong(2) }
        .firstOrNull()
        ?.takeIf { (failures, _) -> failures >= max }
        ?.let { (_, updatedAt) -> (updatedAt + lock.inWholeMilliseconds - clock()).milliseconds }
        ?.takeIf { it.isPositive() }

    private fun count(name: String, ip: String, lock: Duration) {
        val now = clock()
        // One statement, so that servers sharing the database cannot lose a failure.
        fun increment() = database.update(
            "UPDATE superauth_attempts SET failures = CASE WHEN updated_at <= ? THEN 1 ELSE failures + 1 END, " +
                "updated_at = ? WHERE name_key = ? AND ip = ?",
            now - lock.inWholeMilliseconds, now, key(name), ip,
        )
        if (increment() > 0) return
        runCatching {
            database.update("INSERT INTO superauth_attempts VALUES (?, ?, 1, ?)", key(name), ip, now)
        }.onFailure {
            // Someone else inserted the row first.
            if (increment() == 0) throw it
        }
    }

    private fun key(name: String) = name.lowercase(Locale.ROOT)

    private companion object {
        const val ACCOUNT = "*"
    }
}
