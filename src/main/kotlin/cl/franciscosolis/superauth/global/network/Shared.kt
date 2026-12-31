package cl.franciscosolis.superauth.global.network

import cl.franciscosolis.simplecoreapi.modules.database.Database
import java.util.UUID

/** The settings and texts that the servers of a database have in common. Every call blocks. */
class Shared(private val database: Database) {

    init {
        database.migrate(
            listOf("CREATE TABLE IF NOT EXISTS superauth_shared (name VARCHAR(190) PRIMARY KEY, value TEXT NOT NULL)"),
            namespace = "superauth-shared",
        )
    }

    /** Changes whenever a value does; `null` while nothing is shared. */
    fun revision(): String? = database.query("SELECT value FROM superauth_shared WHERE name = ?", REVISION) { it.getString(1) }
        .firstOrNull()

    fun all(): Map<String, String> =
        database.query("SELECT name, value FROM superauth_shared WHERE name <> ?", REVISION) { it.getString(1) to it.getString(2) }
            .toMap()

    fun put(values: Map<String, String>) {
        if (values.isEmpty()) return
        database.transaction {
            (values + (REVISION to UUID.randomUUID().toString())).forEach { (name, value) ->
                update("REPLACE INTO superauth_shared VALUES (?, ?)", name, value)
            }
        }
    }

    private companion object {
        const val REVISION = "#revision"
    }
}

/**
 * What to do so that the values here ([local]) and the shared ones ([remote]) agree, given what was
 * shared the last time ([known], `null` when starting): what to share, and what to take. A value
 * changed here wins; when starting, the shared one does.
 */
fun merge(local: Map<String, String>, known: Map<String, String>?, remote: Map<String, String>): Pair<Map<String, String>, Map<String, String>> {
    val share = local.filter { (name, value) ->
        name !in remote || (known != null && value != known[name])
    }
    val take = remote.filter { (name, value) -> name in local && name !in share && local[name] != value }
    return share to take
}
