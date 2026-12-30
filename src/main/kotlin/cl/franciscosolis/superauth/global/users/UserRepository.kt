package cl.franciscosolis.superauth.global.users

import cl.franciscosolis.simplecoreapi.modules.database.Database
import cl.franciscosolis.superauth.server.playtime
import java.sql.ResultSet
import java.util.Locale
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** How a player types their password. */
enum class AuthMethod { DIALOG, GUI, COMMANDS }

data class User(
    val name: String,
    val passwordHash: String,
    val method: AuthMethod,
    /** The Mojang account that was verified as the owner, or `null` outside premium mode. */
    val premiumUuid: UUID? = null,
    val lastIp: String? = null,
    /** Has played with an administration permission, on this server or another. */
    val staff: Boolean = false,
    /** How long they have played, as far as a server has said. */
    val playtime: Duration = Duration.ZERO,
) {
    val premium: Boolean get() = premiumUuid != null
}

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
                    "premium BOOLEAN NOT NULL DEFAULT FALSE, " + // Unused: see premium_uuid.
                    "last_ip VARCHAR(45))",
                "ALTER TABLE superauth_users ADD COLUMN premium_uuid VARCHAR(36)",
                "ALTER TABLE superauth_users ADD COLUMN staff BOOLEAN NOT NULL DEFAULT FALSE",
                "ALTER TABLE superauth_users ADD COLUMN playtime_seconds BIGINT NOT NULL DEFAULT 0",
            ),
            namespace = "superauth",
        )
    }

    fun find(name: String): User? = database.query(
        "SELECT name, password_hash, auth_method, premium_uuid, last_ip, staff, playtime_seconds FROM superauth_users WHERE name_key = ?",
        key(name),
        map = ::read,
    ).firstOrNull()

    /** Every account, by name. */
    fun all(): List<User> = database.query(
        "SELECT name, password_hash, auth_method, premium_uuid, last_ip, staff, playtime_seconds FROM superauth_users ORDER BY name_key",
        map = ::read,
    )

    /** @return `false` if there already is an account with that name. */
    fun create(user: User): Boolean = runCatching {
        database.update(
            "INSERT INTO superauth_users (name_key, name, password_hash, auth_method, premium_uuid, last_ip, staff, playtime_seconds) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            key(user.name), user.name, user.passwordHash, user.method.name, user.premiumUuid?.toString(), user.lastIp, user.staff,
            user.playtime.inWholeSeconds,
        )
    }.map { true }.getOrElse { if (find(user.name) == null) throw it else false }

    /** @return `false` if the password is no longer [passwordHash]. */
    fun updateLastIp(name: String, passwordHash: String, ip: String): Boolean = database.update(
        "UPDATE superauth_users SET last_ip = ? WHERE name_key = ? AND password_hash = ?",
        ip, key(name), passwordHash,
    ) > 0

    /** @return `false` if the password is no longer [oldHash]. */
    fun updatePassword(name: String, oldHash: String, newHash: String): Boolean = database.update(
        "UPDATE superauth_users SET password_hash = ? WHERE name_key = ? AND password_hash = ?",
        newHash, key(name), oldHash,
    ) > 0

    /**
     * Turns premium mode on for the Mojang account [uuid], or off with `null`. Also takes the capital
     * letters of [name]: Mojang's are the ones a premium player joins with.
     */
    fun setPremium(name: String, uuid: UUID?) {
        database.update("UPDATE superauth_users SET premium_uuid = ?, name = ? WHERE name_key = ?", uuid?.toString(), name, key(name))
    }

    fun markStaff(name: String) {
        database.update("UPDATE superauth_users SET staff = ? WHERE name_key = ?", true, key(name))
    }

    /** Never goes back: each server only knows of the time played on it. */
    fun recordPlaytime(name: String, playtime: Duration) {
        database.update(
            "UPDATE superauth_users SET playtime_seconds = ? WHERE name_key = ? AND playtime_seconds < ?",
            playtime.inWholeSeconds, key(name), playtime.inWholeSeconds,
        )
    }

    fun addPlaytime(name: String, duration: Duration) {
        database.update(
            "UPDATE superauth_users SET playtime_seconds = playtime_seconds + ? WHERE name_key = ?",
            duration.inWholeSeconds, key(name),
        )
    }

    /** @return `true` if there was such an account. */
    fun delete(name: String): Boolean =
        database.update("DELETE FROM superauth_users WHERE name_key = ?", key(name)) > 0

    private fun key(name: String) = name.lowercase(Locale.ROOT)

    private fun read(row: ResultSet) = User(
        name = row.getString(1),
        passwordHash = row.getString(2),
        method = AuthMethod.valueOf(row.getString(3)),
        premiumUuid = row.getString(4)?.let(UUID::fromString),
        lastIp = row.getString(5),
        staff = row.getBoolean(6),
        playtime = row.getLong(7).seconds,
    )
}
