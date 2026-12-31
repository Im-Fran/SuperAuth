package cl.franciscosolis.superauth.server

import cl.franciscosolis.superauth.server.storage.NetworkSync
import cl.franciscosolis.superauth.global.network.Passes
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.database.Database
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import cl.franciscosolis.superauth.global.AttemptLimiter
import cl.franciscosolis.superauth.global.AuthService
import cl.franciscosolis.superauth.global.SessionStore
import cl.franciscosolis.superauth.global.attack.AttackModeStore
import cl.franciscosolis.superauth.global.attack.attackGate
import cl.franciscosolis.superauth.global.looksLikeTypedPassword
import cl.franciscosolis.superauth.global.openDatabase
import cl.franciscosolis.superauth.global.premium.PremiumRequests
import cl.franciscosolis.superauth.global.users.Administration
import cl.franciscosolis.superauth.global.users.UserRepository
import cl.franciscosolis.superauth.global.users.copyUsers
import cl.franciscosolis.superauth.global.vpnblocker.antiVpn
import cl.franciscosolis.superauth.server.commands.AdminCommand
import cl.franciscosolis.superauth.server.commands.AuthCommands
import cl.franciscosolis.superauth.server.commands.CommandRegistry
import cl.franciscosolis.superauth.server.guis.account.AccountMenus
import cl.franciscosolis.superauth.server.guis.admin.AdminMenus
import cl.franciscosolis.superauth.server.guis.admin.ConfigMenus
import cl.franciscosolis.superauth.server.guis.admin.ScriptMenus
import cl.franciscosolis.superauth.server.guis.admin.TextMenus
import cl.franciscosolis.superauth.server.guis.auth.CaptchaPrompt
import cl.franciscosolis.superauth.server.guis.auth.DialogPrompt
import cl.franciscosolis.superauth.server.guis.auth.PinMenu
import cl.franciscosolis.superauth.server.languages.Messages
import cl.franciscosolis.superauth.server.listeners.BlockListener
import cl.franciscosolis.superauth.server.listeners.ConnectionListener
import cl.franciscosolis.superauth.server.listeners.LogFilter
import cl.franciscosolis.superauth.server.managers.AdminAction
import cl.franciscosolis.superauth.server.managers.AdminActions
import cl.franciscosolis.superauth.server.managers.AuthSpawn
import cl.franciscosolis.superauth.server.managers.Extensions
import cl.franciscosolis.superauth.server.managers.Lobbies
import cl.franciscosolis.superauth.server.managers.LobbyProtection
import cl.franciscosolis.superauth.server.managers.OpGuard
import cl.franciscosolis.superauth.server.managers.OpRevocations
import cl.franciscosolis.superauth.server.managers.ScriptStore
import cl.franciscosolis.superauth.server.managers.ServerOpList
import cl.franciscosolis.superauth.server.managers.Stash
import cl.franciscosolis.superauth.server.managers.placeholder
import cl.franciscosolis.superauth.server.memory.AuthState
import cl.franciscosolis.superauth.server.memory.VerifiedLogins
import cl.franciscosolis.superauth.server.storage.Settings
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.logging.Level
import kotlin.time.Duration.Companion.seconds
import org.bukkit.event.HandlerList
import org.bukkit.plugin.java.JavaPlugin

/** What [SuperAuthPlugin.startPremium] is given: premium mode without a proxy is per server. */
class PremiumContext(
    val auth: ServerAuth,
    val database: Database,
    val users: UserRepository,
    val requests: PremiumRequests,
    val verified: VerifiedLogins,
    val registry: CommandRegistry,
)

/** Backend side: authentication, captcha and user management, on Paper and on Spigot. */
abstract class SuperAuthPlugin : JavaPlugin() {

    protected abstract val platform: ServerPlatform

    private var logFilter: LogFilter? = null
    private var configMenus: ConfigMenus? = null
    private var textMenus: TextMenus? = null
    private val registry = CommandRegistry(
        { name, aliases, complete, execute -> platform.registerCommand(name, aliases, complete, execute) },
        { platform.unregisterCommand(it) },
    )
    private var captcha: CaptchaPrompt? = null
    private var pins: PinMenu? = null
    private var users: UserRepository? = null
    private var extensions: Extensions? = null
    private lateinit var scripts: ScriptStore
    private lateinit var ops: OpGuard
    private lateinit var stash: Stash
    /** Survives a reload: nobody has to authenticate again because of it. */
    private val state = AuthState()
    private val verified = VerifiedLogins()
    private var commands: List<String> = emptyList()
    /** Also the names commands had before a reload: someone may still type one, with their password. */
    private val secretCommands = mutableSetOf<String>()
    private val adminCommands = mutableSetOf<String>()
    protected lateinit var config: YamlFile
        private set
    private lateinit var database: Database
    private lateinit var databaseType: String
    private lateinit var messages: Messages

    /** What has to be in place before anyone joins. */
    protected open fun install() {}

    protected open fun uninstall() {}

    /** Starts premium mode as this server can, and names the commands it registered. */
    protected open fun startPremium(context: PremiumContext): List<String> = emptyList()

    override fun onDisable() {
        uninstall()
        pins?.retire()
        // Before the server saves them: nobody keeps the captcha map.
        captcha?.let { server.onlinePlayers.forEach(it::cancel) }
        if (::stash.isInitialized) server.onlinePlayers.forEach(stash::restore)
        recordPlaytimes()
        if (::ops.isInitialized) ops.restoreAll()
        logFilter?.uninstall()
    }

    override fun onEnable() {
        // Any failure here would leave an offline server running without authentication.
        runCatching {
            config = requireModule<FilesModule>().yaml(dataFolder, "config.yml", Settings.DEFAULTS)
            databaseType = config.getString("database.type").orEmpty().lowercase()
            database = openDatabase(this, config, dataFolder)
            server.messenger.registerOutgoingPluginChannel(this, "BungeeCord")
            ops = OpGuard(File(dataFolder, "suspended-ops.txt"), ServerOpList(), logger::warning).also { it.restoreAll() }
            stash = Stash(this, platform)
            scripts = ScriptStore(File(dataFolder, "scripts"), logger::warning)
            platform.registerPlaceholders("superauth") { player, params ->
                player?.let { placeholder(state, it.uniqueId, params) }
            }
            // Only MySQL can be shared by several servers.
            if (databaseType == "mysql") NetworkSync(platform, database, config, ::reload) { messages.reload() }.start()
            install()
            start()
        }.onFailure(::shutdown)
    }

    // Here and now: nothing left in the background would be written.
    private fun recordPlaytimes() {
        val users = users ?: return
        server.onlinePlayers.filter { state.isAuthenticated(it.uniqueId) }
            .forEach { users.recordPlaytime(it.name, it.playtime) }
    }

    private fun shutdown(cause: Throwable) {
        logger.log(Level.SEVERE, "SuperAuth could not start, shutting the server down", cause)
        server.shutdown()
    }

    /** Reads the configuration and the texts again. The database stays as it was until a restart. */
    private fun reload() {
        val before = databaseSettings()
        // Fails here on a broken file, with everything still in place.
        config.reload()
        config.applyDefaults(Settings.DEFAULTS)
        Settings(config)
        scripts.reload()
        if (databaseSettings() != before) logger.warning("database.* changed: it applies after a restart")

        pins?.retire()
        server.onlinePlayers.filterNot { state.isAuthenticated(it.uniqueId) }.forEach {
            captcha?.cancel(it)
            platform.closeDialog(it)
            it.closeInventory()
        }
        // The old listeners and filter stay until the new ones are in, so there is no gap.
        val listeners = HandlerList.getRegisteredListeners(this).map { it.listener }.toSet()
        val filter = logFilter
        val names = commands
        runCatching(::start).onFailure(::shutdown)
        listeners.forEach(HandlerList::unregisterAll)
        filter?.uninstall()
        (names - commands.toSet()).forEach(registry::unregister)
        // Paper builds each client's commands off the main thread and can trip over the registrations
        // above: send them again once they are done.
        platform.runLater(1.seconds) { server.onlinePlayers.forEach { it.updateCommands() } }
    }

    private fun databaseSettings() = config.section("database")?.toMap()

    private fun start() {
        val settings = Settings(config)
        if (settings.unknownActions.isNotEmpty()) {
            logger.warning("Unknown blocked-actions ${settings.unknownActions}: blocking every action")
        }
        if (listOf("before-register", "before-login", "after-register", "after-login").any { config.getStringList("actions.$it").isNotEmpty() }) {
            logger.warning("actions.* of config.yml is no longer run: move those lines to a script in scripts/")
        }
        val spawn = AuthSpawn(config, Lobbies(logger, platform::freeze), stash, logger::warning)
        // Now rather than when the first player arrives.
        spawn.target()
        val users = UserRepository(database).also { this.users = it }
        val attackMode = AttackModeStore(database)
        val sessions = SessionStore(database, settings.session)
        val service = AuthService(users, AttemptLimiter(database, settings.limits), sessions, settings.passwordLength)
        val messages = Messages(platform, settings.language).also { this.messages = it }
        val auth = ServerAuth(platform, service, state, settings, messages, database, scripts, ops, spawn)
        extensions?.stop()
        extensions = auth.extensions
        // Before the commands exist, so that no password is ever logged.
        listOf(settings.register, settings.login, settings.changePassword, settings.pin).forEach { secretCommands += it.all }
        adminCommands += settings.admin.all
        logFilter = LogFilter(secretCommands.toSet(), admin = adminCommands.toSet()).also { it.install() }
        val pinMenu = PinMenu(auth).also { pins = it }
        server.pluginManager.registerEvents(pinMenu, this)
        server.pluginManager.registerEvents(OpRevocations(ops), this)
        server.pluginManager.registerEvents(
            LobbyProtection { state.isAuthenticated(it.uniqueId) && it.hasPermission(AdminAction.LOBBY.permission) },
            this,
        )
        val captcha = CaptchaPrompt(auth, pinMenu).also { this.captcha = it }
        server.pluginManager.registerEvents(captcha, this)
        // Behind a proxy, who already authenticated arrives with a pass of it.
        val passes = if (platform.behindProxy) Passes(database) else null
        val connections = ConnectionListener(
            auth, pinMenu, DialogPrompt(auth), captcha, backendAntiVpn(), backendGate(settings, attackMode), verified, passes,
        )
        server.pluginManager.registerEvents(connections, this)
        val authCommands = AuthCommands(auth, pinMenu, captcha, registry).also { it.register() }
        val requests = PremiumRequests(database)
        val administration = Administration(users, sessions, requests)
        val premiumCommands = startPremium(PremiumContext(auth, database, users, requests, verified, registry))
        val actions = AdminActions(auth, administration, captcha, ::reload, { type -> copy(users, type) }, databaseType, attackMode)
        val accounts = AccountMenus(auth, actions, settings.premiumAutologin && (platform.behindProxy || premiumCommands.isNotEmpty()))
        val scriptMenus = ScriptMenus(auth, actions)
        val configMenus = ConfigMenus(auth, actions, config, ::reload) { checkNotNull(this.configMenus) }
        this.configMenus = configMenus
        val textMenus = TextMenus(auth, actions, ::reload) { checkNotNull(this.textMenus) }
        this.textMenus = textMenus
        val panel = AdminMenus(auth, actions, accounts, configMenus, scriptMenus, textMenus)
        accounts.admin = panel
        configMenus.back = panel::open
        scriptMenus.back = panel::open
        textMenus.back = panel::open
        configMenus.lobby = accounts::openSpawn
        AdminCommand(auth, actions, accounts, scriptMenus, configMenus, registry).register()
        commands = listOf(
            settings.register, settings.login, settings.changePassword, settings.pin, settings.captcha, settings.admin,
        ).map { it.name } + premiumCommands
        val blocks = BlockListener(state, authCommands::allows, settings.blockedActions, { message ->
                looksLikeTypedPassword(
                    message,
                    login = settings.login.all.toSet(),
                    register = settings.register.all.toSet(),
                    other = settings.changePassword.all.toSet(),
                    minLength = settings.passwordLength.first,
                    pin = settings.pin.all.toSet(),
                    admin = settings.admin.all.toSet(),
                )
        }, pinMenu::owns, captcha::holds) { player -> auth.messages.send(player, "warning.password-in-chat") }
        (platform.extraListeners(blocks, stash) + blocks).forEach { server.pluginManager.registerEvents(it, this) }
        // Enabled or reloaded with players inside.
        server.onlinePlayers.filterNot { state.isAuthenticated(it.uniqueId) }
            .forEach { connections.welcome(it, resume = false) }
        server.onlinePlayers.filter { state.isAuthenticated(it.uniqueId) }.forEach(auth.extensions::resume)
    }

    private fun backendGate(settings: Settings, mode: AttackModeStore) =
        if (platform.behindProxy) null else attackGate(settings.attack, mode, logger::warning)

    // Behind a proxy the addresses are checked there, before they get here.
    private fun backendAntiVpn() = antiVpn(config, logger::warning)?.let {
        if (!platform.behindProxy) return@let it
        logger.info("Behind a proxy: the AntiVPN check is made by SuperAuth on the proxy")
        null
    }

    private fun copy(users: UserRepository, type: String): Pair<Int, Int> =
        openDatabase(this, config, dataFolder, type).use { copyUsers(users, UserRepository(it)) }
}
