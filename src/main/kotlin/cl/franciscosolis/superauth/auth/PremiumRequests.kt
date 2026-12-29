package cl.franciscosolis.superauth.auth

import cl.franciscosolis.simplecoreapi.modules.database.Database
import java.util.Locale
import kotlin.time.Duration.Companion.minutes

/** Who asked for premium mode and has yet to be verified by Mojang. Every call blocks. */
class PremiumRequests(
    private val database: Database,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    init {
        database.migrate(
            listOf(
                "CREATE TABLE IF NOT EXISTS superauth_premium (name_key VARCHAR(16) PRIMARY KEY, " +
                    "ip VARCHAR(45) NOT NULL, expires_at BIGINT NOT NULL)",
            ),
            namespace = "superauth-premium",
        )
    }

    fun request(name: String, ip: String) {
        database.transaction {
            update("DELETE FROM superauth_premium WHERE name_key = ?", key(name))
            update("INSERT INTO superauth_premium VALUES (?, ?, ?)", key(name), ip, clock() + DURATION.inWholeMilliseconds)
        }
    }

    /** Whether [name] asked from [ip] a moment ago. It counts only once. */
    fun consume(name: String, ip: String): Boolean = database.update(
        "DELETE FROM superauth_premium WHERE name_key = ? AND ip = ? AND expires_at > ?",
        key(name), ip, clock(),
    ) > 0

    private fun key(name: String) = name.lowercase(Locale.ROOT)

    private companion object {
        val DURATION = 5.minutes
    }
}
