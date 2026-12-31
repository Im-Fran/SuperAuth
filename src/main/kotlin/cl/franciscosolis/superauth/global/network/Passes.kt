package cl.franciscosolis.superauth.global.network

import cl.franciscosolis.simplecoreapi.modules.database.Database
import java.util.Locale
import kotlin.time.Duration.Companion.seconds

/**
 * One time passes of a network: the proxy issues one when it moves a player who has authenticated,
 * and the server they arrive at consumes it. Whoever joins a server directly has none, and unlike a
 * plugin message it cannot be forged from the connection of a player. Every call blocks.
 */
class Passes(
    private val database: Database,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    init {
        database.migrate(
            listOf(
                "CREATE TABLE IF NOT EXISTS superauth_passes (name_key VARCHAR(16) PRIMARY KEY, " +
                    "ip VARCHAR(45) NOT NULL, expires_at BIGINT NOT NULL)",
            ),
            namespace = "superauth-passes",
        )
    }

    fun issue(name: String, ip: String) {
        database.update("REPLACE INTO superauth_passes VALUES (?, ?, ?)", key(name), ip, clock() + DURATION.inWholeMilliseconds)
    }

    /** Whether the proxy just sent [name] from [ip]. A pass counts only once. */
    fun consume(name: String, ip: String): Boolean = database.update(
        "DELETE FROM superauth_passes WHERE name_key = ? AND ip = ? AND expires_at > ?",
        key(name), ip, clock(),
    ) > 0

    private fun key(name: String) = name.lowercase(Locale.ROOT)

    private companion object {
        val DURATION = 15.seconds
    }
}
