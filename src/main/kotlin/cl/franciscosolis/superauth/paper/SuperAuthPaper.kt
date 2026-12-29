package cl.franciscosolis.superauth.paper

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.paper.modules.files.yaml
import cl.franciscosolis.superauth.auth.AttemptLimiter
import cl.franciscosolis.superauth.auth.AuthService
import cl.franciscosolis.superauth.auth.SessionStore
import cl.franciscosolis.superauth.auth.UserRepository
import cl.franciscosolis.superauth.auth.looksLikeTypedPassword
import cl.franciscosolis.superauth.auth.openDatabase
import org.bukkit.plugin.java.JavaPlugin
import java.util.logging.Level

/** Backend side: authentication, captcha and user management. */
class SuperAuthPaper : JavaPlugin() {

    private var logFilter: LogFilter? = null
    private var captcha: CaptchaPrompt? = null

    override fun onDisable() {
        // Before the server saves them: nobody keeps the captcha map.
        captcha?.let { server.onlinePlayers.forEach(it::cancel) }
        logFilter?.uninstall()
    }

    override fun onEnable() {
        // Any failure here would leave an offline server running without authentication.
        runCatching(::start).onFailure {
            logger.log(Level.SEVERE, "SuperAuth could not start, shutting the server down", it)
            server.shutdown()
        }
    }

    private fun start() {
        val file = requireModule<FilesModule>().yaml(this, "config.yml", Settings.DEFAULTS)
        val settings = Settings(file)
        if (settings.unknownActions.isNotEmpty()) {
            logger.warning("Unknown blocked-actions ${settings.unknownActions}: blocking every action")
        }
        val database = openDatabase(this, file, dataFolder)
        val service = AuthService(
            UserRepository(database),
            AttemptLimiter(database, settings.limits),
            SessionStore(database, settings.session),
            settings.passwordLength,
        )
        val auth = PaperAuth(this, service, AuthState(), settings, Messages(this, settings.language), database)
        // Before the commands exist, so that no password is ever logged.
        val secret = listOf(settings.register, settings.login, settings.changePassword, settings.pin).flatMap { it.all }.toSet()
        logFilter = LogFilter(secret).also { it.install() }
        val pinMenu = PinMenu(auth)
        server.pluginManager.registerEvents(pinMenu, this)
        val captcha = CaptchaPrompt(auth, pinMenu).also { this.captcha = it }
        server.pluginManager.registerEvents(captcha, this)
        val connections = ConnectionListener(auth, pinMenu, DialogPrompt(auth), captcha)
        server.pluginManager.registerEvents(connections, this)
        val commands = AuthCommands(auth, pinMenu, captcha).also { it.register() }
        server.pluginManager.registerEvents(
            BlockListener(auth.state, commands::allows, settings.blockedActions, { message ->
                looksLikeTypedPassword(
                    message,
                    login = settings.login.all.toSet(),
                    register = settings.register.all.toSet(),
                    other = settings.changePassword.all.toSet(),
                    minLength = settings.passwordLength.first,
                    pin = settings.pin.all.toSet(),
                )
            }, pinMenu::owns, captcha::holds) { player -> auth.messages.send(player, "warning.password-in-chat") },
            this,
        )
        // Enabled with players inside, after a reload: none of them is authenticated.
        server.onlinePlayers.forEach { connections.welcome(it, resume = false) }
    }
}
