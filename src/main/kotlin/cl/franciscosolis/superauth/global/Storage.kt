package cl.franciscosolis.superauth.global

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.database.Database
import cl.franciscosolis.simplecoreapi.modules.database.DatabaseModule
import cl.franciscosolis.simplecoreapi.modules.database.MySqlConfig
import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import java.io.File

/** `database.*` of `config.yml`, shared by the server and the proxy. */
fun databaseDefaults(type: String): Map<String, Any> = mapOf(
    "database.type" to type,
    "database.host" to "localhost",
    "database.port" to 3306,
    "database.name" to "superauth",
    "database.username" to "superauth",
    "database.password" to "",
    "database.ssl-mode" to "",
)

fun openDatabase(
    owner: Any,
    config: YamlFile,
    dataFolder: File,
    /** `sqlite` or `mysql`; by default the one configured. */
    type: String? = config.getString("database.type")?.lowercase(),
): Database {
    val databases = requireModule<DatabaseModule>()
    return when (type) {
        "sqlite" -> databases.sqlite(owner, File(dataFolder, "users.db"))
        "mysql" -> databases.mysql(
            owner,
            mySqlConfig(
                host = config.getString("database.host", "localhost")!!,
                port = config.getInt("database.port", 3306),
                database = config.getString("database.name", "superauth")!!,
                username = config.getString("database.username", "superauth")!!,
                password = config.getString("database.password", "")!!,
                sslMode = config.getString("database.ssl-mode", "")!!,
            ),
        )
        else -> error("database.type must be sqlite or mysql, not $type")
    }
}

/** Without [sslMode] the library decides: none on this machine, a verified certificate anywhere else. */
fun mySqlConfig(host: String, port: Int, database: String, username: String, password: String, sslMode: String): MySqlConfig {
    val config = MySqlConfig(host = host, port = port, database = database, username = username, password = password)
    return if (sslMode.isBlank()) config else config.copy(sslMode = sslMode.trim().lowercase())
}
