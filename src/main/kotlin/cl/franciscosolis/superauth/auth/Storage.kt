package cl.franciscosolis.superauth.auth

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
            MySqlConfig(
                host = config.getString("database.host", "localhost")!!,
                port = config.getInt("database.port", 3306),
                database = config.getString("database.name", "superauth")!!,
                username = config.getString("database.username", "superauth")!!,
                password = config.getString("database.password", "")!!,
            ),
        )
        else -> error("database.type must be sqlite or mysql, not $type")
    }
}
