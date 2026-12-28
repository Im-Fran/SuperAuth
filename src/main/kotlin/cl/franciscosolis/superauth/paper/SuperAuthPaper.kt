package cl.franciscosolis.superauth.paper

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.paper.modules.files.yaml
import cl.franciscosolis.superauth.auth.UserRepository
import cl.franciscosolis.superauth.auth.databaseDefaults
import cl.franciscosolis.superauth.auth.openDatabase
import org.bukkit.plugin.java.JavaPlugin

/** Backend side: authentication, captcha and user management. */
class SuperAuthPaper : JavaPlugin() {

    lateinit var users: UserRepository
        private set

    override fun onEnable() {
        val config = requireModule<FilesModule>().yaml(this, "config.yml", databaseDefaults("sqlite"))
        // Failing here would leave an offline server running without authentication.
        runCatching { users = UserRepository(openDatabase(this, config, dataFolder)) }.onFailure {
            logger.severe("Could not open the database, shutting the server down: ${it.message}")
            server.shutdown()
        }
    }
}
