package cl.franciscosolis.superauth.auth

import cl.franciscosolis.simplecoreapi.modules.database.Database
import java.sql.ResultSet
import java.util.Locale

/** How a player types their password. */
enum class AuthMethod { DIALOG, GUI, COMMANDS }

data class User(
    val name: String,
    val passwordHash: String,
    val method: AuthMethod,
    val premium: Boolean = false,
)

/**
 * Registered players. Names are compared ignoring case: on an offline mode server `Fran` and `fran`
 * would otherwise be two accounts. Every call blocks.
 */
class UserRepository(private val database: Database) {

    init {
        database.migrate(
            listOf(
                "CREATE TABLE IF NOT EXISTS superauth_users (" +
                    "name_key VARCHAR(16) PRIMARY KEY, " +
                    "name VARCHAR(16) NOT NULL, " +
                    "password_hash VARCHAR(255) NOT NULL, " +
                    "auth_method VARCHAR(16) NOT NULL, " +
                    "premium BOOLEAN NOT NULL DEFAULT FALSE)",
            ),
            namespace = "superauth",
        )
    }

    fun find(name: String): User? = database.query(
        "SELECT name, password_hash, auth_method, premium FROM superauth_users WHERE name_key = ?",
        key(name),
        map = ::read,
    ).firstOrNull()

    /** Inserts or replaces the account with the name of [user]. */
    fun save(user: User) {
        database.transaction {
            val updated = update(
                "UPDATE superauth_users SET name = ?, password_hash = ?, auth_method = ?, premium = ? WHERE name_key = ?",
                user.name, user.passwordHash, user.method.name, user.premium, key(user.name),
            )
            if (updated == 0) {
                update(
                    "INSERT INTO superauth_users (name_key, name, password_hash, auth_method, premium) VALUES (?, ?, ?, ?, ?)",
                    key(user.name), user.name, user.passwordHash, user.method.name, user.premium,
                )
            }
        }
    }

    /** @return `true` if there was such an account. */
    fun delete(name: String): Boolean =
        database.update("DELETE FROM superauth_users WHERE name_key = ?", key(name)) > 0

    private fun key(name: String) = name.lowercase(Locale.ROOT)

    private fun read(row: ResultSet) = User(
        name = row.getString(1),
        passwordHash = row.getString(2),
        method = AuthMethod.valueOf(row.getString(3)),
        premium = row.getBoolean(4),
    )
}
