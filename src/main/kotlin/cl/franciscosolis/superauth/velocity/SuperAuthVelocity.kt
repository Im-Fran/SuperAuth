package cl.franciscosolis.superauth.velocity

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.velocity.modules.files.yaml
import cl.franciscosolis.superauth.auth.UserRepository
import cl.franciscosolis.superauth.auth.databaseDefaults
import cl.franciscosolis.superauth.auth.openDatabase
import com.google.inject.Inject
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent
import com.velocitypowered.api.plugin.annotation.DataDirectory
import java.nio.file.Path

/** Proxy side: premium mode. It shares the database with the backend servers, so it needs MySQL. */
class SuperAuthVelocity @Inject constructor(@param:DataDirectory private val dataDirectory: Path) {

    lateinit var users: UserRepository
        private set

    @Subscribe
    fun onInitialize(event: ProxyInitializeEvent) {
        val config = requireModule<FilesModule>().yaml(this, "config.yml", databaseDefaults("mysql"))
        users = UserRepository(openDatabase(this, config, dataDirectory.toFile()))
    }
}
