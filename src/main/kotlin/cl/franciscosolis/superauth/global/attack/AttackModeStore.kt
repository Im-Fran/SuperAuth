package cl.franciscosolis.superauth.global.attack

import cl.franciscosolis.simplecoreapi.modules.database.Database
import kotlin.time.Duration

/** The [AttackMode] chosen, in the database so that the proxy reads what a server wrote. Every call blocks. */
class AttackModeStore(private val database: Database, private val clock: () -> Long = System::currentTimeMillis) {

    init {
        database.migrate(
            listOf(
                "CREATE TABLE IF NOT EXISTS superauth_attack (id INT PRIMARY KEY, mode VARCHAR(8) NOT NULL)",
                "CREATE TABLE IF NOT EXISTS superauth_attack_flood (id INT PRIMARY KEY, until_at BIGINT NOT NULL)",
            ),
            namespace = "superauth-attack",
        )
    }

    fun get(): AttackMode = database.query("SELECT mode FROM superauth_attack WHERE id = 1") { AttackMode.valueOf(it.getString(1)) }
        .firstOrNull() ?: AttackMode.AUTO

    fun set(mode: AttackMode) {
        if (database.update("UPDATE superauth_attack SET mode = ? WHERE id = 1", mode.name) == 0) {
            database.update("INSERT INTO superauth_attack (id, mode) VALUES (1, ?)", mode.name)
        }
    }

    /** `auto` turned itself on and stays so for [remaining]: the gate is on the proxy, the command is not. */
    fun flooded(remaining: Duration) {
        database.update("REPLACE INTO superauth_attack_flood VALUES (1, ?)", clock() + remaining.inWholeMilliseconds)
    }

    /** Whether `auto` is on right now. */
    fun isFlooded(): Boolean = database.query(
        "SELECT 1 FROM superauth_attack_flood WHERE id = 1 AND until_at > ?",
        clock(),
    ) { true }.isNotEmpty()
}

/** The gate whose `auto` mode says in the log and in the database when it turns on. */
fun attackGate(limits: AttackLimits, store: AttackModeStore, warn: (String) -> Unit) =
    AttackGate(limits, store::get) { starting, remaining ->
        if (starting) warn("Too many connections: the under attack mode turned on by itself")
        // Only what is shown: a failure here must not keep anyone out.
        runCatching { store.flooded(remaining) }.onFailure { warn("Could not save that the under attack mode is on: $it") }
    }
