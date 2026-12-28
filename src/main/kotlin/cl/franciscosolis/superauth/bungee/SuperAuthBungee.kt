package cl.franciscosolis.superauth.bungee

import cl.franciscosolis.simplecoreapi.bungee.modules.files.yaml
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.superauth.auth.UserRepository
import cl.franciscosolis.superauth.auth.databaseDefaults
import cl.franciscosolis.superauth.auth.openDatabase
import net.md_5.bungee.api.plugin.Plugin

/** Proxy side: premium mode. It shares the database with the backend servers, so it needs MySQL. */
class SuperAuthBungee : Plugin() {

    lateinit var users: UserRepository
        private set

    override fun onEnable() {
        val config = requireModule<FilesModule>().yaml(this, "config.yml", databaseDefaults("mysql"))
        users = UserRepository(openDatabase(this, config, dataFolder))
    }
}
