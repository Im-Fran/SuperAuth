package cl.franciscosolis.superauth.auth

import cl.franciscosolis.simplecoreapi.modules.database.Database

/** The [AttackMode] chosen, in the database so that the proxy reads what a server wrote. Every call blocks. */
class AttackModeStore(private val database: Database) {

    init {
        database.migrate(
            listOf("CREATE TABLE IF NOT EXISTS superauth_attack (id INT PRIMARY KEY, mode VARCHAR(8) NOT NULL)"),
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
}
