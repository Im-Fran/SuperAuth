package cl.franciscosolis.superauth.auth

import cl.franciscosolis.simplecoreapi.modules.database.Database
import java.util.Locale
import kotlin.time.Duration

/** Lets a player back in without a password from the same IP for [duration]. Every call blocks. */
class SessionStore(
    private val database: Database,
    private val duration: Duration,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    init {
        database.migrate(
            listOf(
                "CREATE TABLE IF NOT EXISTS superauth_sessions (name_key VARCHAR(16) NOT NULL, " +
                    "ip VARCHAR(45) NOT NULL, expires_at BIGINT NOT NULL, PRIMARY KEY (name_key, ip))",
            ),
            namespace = "superauth-sessions",
        )
    }

    fun open(name: String, ip: String) {
        database.transaction {
            update("DELETE FROM superauth_sessions WHERE name_key = ? AND ip = ?", key(name), ip)
            update("INSERT INTO superauth_sessions VALUES (?, ?, ?)", key(name), ip, clock() + duration.inWholeMilliseconds)
        }
    }

    /** Extends the session of [name] on [ip], if it has not been closed. */
    fun renew(name: String, ip: String) {
        database.update(
            "UPDATE superauth_sessions SET expires_at = ? WHERE name_key = ? AND ip = ?",
            clock() + duration.inWholeMilliseconds, key(name), ip,
        )
    }

    fun isValid(name: String, ip: String): Boolean = duration.isPositive() && database.query(
        "SELECT 1 FROM superauth_sessions WHERE name_key = ? AND ip = ? AND expires_at > ?",
        key(name), ip, clock(),
    ) { true }.isNotEmpty()

    /** Ends the sessions of [name] on every IP. */
    fun close(name: String) {
        database.update("DELETE FROM superauth_sessions WHERE name_key = ?", key(name))
    }

    private fun key(name: String) = name.lowercase(Locale.ROOT)
}
