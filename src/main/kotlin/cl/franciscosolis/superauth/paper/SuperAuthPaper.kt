package cl.franciscosolis.superauth.paper

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.paper.modules.files.yaml
import cl.franciscosolis.simplecoreapi.paper.modules.placeholder.PlaceholderModule
import cl.franciscosolis.simplecoreapi.modules.database.Database
import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import cl.franciscosolis.simplecoreapi.paper.modules.command.CommandModule
import cl.franciscosolis.simplecoreapi.paper.modules.tasks.TasksModule
import cl.franciscosolis.superauth.auth.Administration
import cl.franciscosolis.superauth.auth.AttackGate
import cl.franciscosolis.superauth.auth.AttackModeStore
import cl.franciscosolis.superauth.auth.AttemptLimiter
import cl.franciscosolis.superauth.auth.antiVpn
import cl.franciscosolis.superauth.auth.attackGate
import cl.franciscosolis.superauth.auth.PremiumRequests
import cl.franciscosolis.superauth.auth.copyUsers
import cl.franciscosolis.superauth.auth.AuthService
import cl.franciscosolis.superauth.auth.SessionStore
import cl.franciscosolis.superauth.auth.UserRepository
import cl.franciscosolis.superauth.auth.looksLikeTypedPassword
import cl.franciscosolis.superauth.auth.openDatabase
import org.bukkit.event.HandlerList
import org.bukkit.plugin.java.JavaPlugin
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.logging.Level
import kotlin.time.Duration.Companion.seconds

/** Backend side: authentication, captcha and user management. */
class SuperAuthPaper : JavaPlugin() {

    private var logFilter: LogFilter? = null
    private var configMenus: ConfigMenus? = null
    private val registry = CommandRegistry(
        { name, aliases, complete, execute ->
            requireModule<CommandModule>().registerCommand(this, name, aliases, tabCompleter = complete, executor = execute)
        },
        { requireModule<CommandModule>().unregisterCommand(this, it) },
    )
    private var captcha: CaptchaPrompt? = null
    private var users: UserRepository? = null
    private var extensions: Extensions? = null
    private lateinit var scripts: ScriptStore
    private lateinit var ops: OpGuard
    private lateinit var stash: Stash
    /** Survives a reload: nobody has to authenticate again because of it. */
    private val state = AuthState()
    private val verified = VerifiedLogins()
    /** `null` if it cannot be had here: behind a proxy, in online mode, or on a Paper that changed. */
    private var handshake: Handshake? = null
    private var profiles: ProfileCache? = null
    private var premium: PremiumLogin? = null
    private var tabHeads: TabHeads? = null
    private var commands: List<String> = emptyList()
    /** Also the names commands had before a reload: someone may still type one, with their password. */
    private val secretCommands = mutableSetOf<String>()
    private val adminCommands = mutableSetOf<String>()
    private lateinit var config: YamlFile
    private lateinit var database: Database
    private lateinit var databaseType: String

    override fun onDisable() {
        runCatching { handshake?.uninstall() }
        runCatching { tabHeads?.uninstall() }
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
            config = requireModule<FilesModule>().yaml(this, "config.yml", Settings.DEFAULTS)
            databaseType = config.getString("database.type").orEmpty().lowercase()
            database = openDatabase(this, config, dataFolder)
            server.messenger.registerOutgoingPluginChannel(this, "BungeeCord")
            ops = OpGuard(File(dataFolder, "suspended-ops.txt"), ServerOpList(), logger::warning).also { it.restoreAll() }
            stash = Stash(this)
            scripts = ScriptStore(File(dataFolder, "scripts"), logger::warning)
            requireModule<PlaceholderModule>().register(this, "superauth") { player, params ->
                player?.let { placeholder(state, it.uniqueId, params) }
            }
            // First: what listens for verified logins is only registered if there can be any.
            installHandshake()
            installTabHeads()
            start()
        }.onFailure(::shutdown)
    }

    // Nobody is verified without it, and nobody gets in without a password unless verified.
    private fun installHandshake() {
        if (server.serverConfig.isProxyEnabled || server.onlineMode) return
        profiles = runCatching { ProfileCache() }.onFailure {
            logger.log(Level.WARNING, "A premium skin may outlast /cracked until a restart on this version of Paper", it)
        }.getOrNull()
        handshake = runCatching {
            Handshake(logger) { name, ip -> premium?.mustVerify(name, ip) ?: CompletableFuture.completedFuture(false) }
                .also { it.install() }
        }.onFailure {
            logger.log(Level.SEVERE, "Premium mode cannot work on this version of Paper: premium players use their password", it)
        }.getOrNull()
    }

    // In online mode the client already draws them.
    private fun installTabHeads() {
        if (server.onlineMode) return
        tabHeads = runCatching {
            TabHeads(logger) { config.getBoolean("tab.show-heads", true) }.also { it.install() }
        }.onFailure {
            logger.log(Level.WARNING, "No faces in the player list on this version of Paper", it)
        }.getOrNull()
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

        server.onlinePlayers.filterNot { state.isAuthenticated(it.uniqueId) }.forEach {
            captcha?.cancel(it)
            it.closeDialog()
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
        requireModule<TasksModule>().runLater(this, 1.seconds) { server.onlinePlayers.forEach { it.updateCommands() } }
    }

    private fun databaseSettings() = config.section("database")?.toMap()

    private fun start() {
        val settings = Settings(config)
        if (settings.unknownActions.isNotEmpty()) {
            logger.warning("Unknown blocked-actions ${settings.unknownActions}: blocking every action")
        }
        settings.unknownActionLines.forEach { logger.warning("Not an action, ignored: $it") }
        val spawn = AuthSpawn(config, Lobbies(logger), stash, logger::warning)
        // Now rather than when the first player arrives.
        spawn.target()
        val users = UserRepository(database).also { this.users = it }
        val attackMode = AttackModeStore(database)
        val sessions = SessionStore(database, settings.session)
        val service = AuthService(users, AttemptLimiter(database, settings.limits), sessions, settings.passwordLength)
        val auth = PaperAuth(this, service, state, settings, Messages(this, settings.language), database, scripts, ops, spawn)
        extensions?.stop()
        extensions = auth.extensions
        // Before the commands exist, so that no password is ever logged.
        listOf(settings.register, settings.login, settings.changePassword, settings.pin).forEach { secretCommands += it.all }
        adminCommands += settings.admin.all
        logFilter = LogFilter(secretCommands.toSet(), admin = adminCommands.toSet()).also { it.install() }
        val pinMenu = PinMenu(auth)
        server.pluginManager.registerEvents(pinMenu, this)
        server.pluginManager.registerEvents(OpRevocations(ops), this)
        server.pluginManager.registerEvents(
            LobbyProtection { state.isAuthenticated(it.uniqueId) && it.hasPermission(AdminAction.LOBBY.permission) },
            this,
        )
        val captcha = CaptchaPrompt(auth, pinMenu).also { this.captcha = it }
        server.pluginManager.registerEvents(captcha, this)
        val connections = ConnectionListener(auth, pinMenu, DialogPrompt(auth), captcha, backendAntiVpn(), backendGate(settings, attackMode), verified)
        server.pluginManager.registerEvents(connections, this)
        val authCommands = AuthCommands(auth, pinMenu, captcha, registry).also { it.register() }
        val requests = PremiumRequests(database)
        val administration = Administration(users, sessions, requests)
        val premium = PremiumLogin(auth, database, users, requests, verified) { profiles?.forget(it) }.also { this.premium = it }
        // Only where this plugin does the verifying: behind a proxy or in online mode every UUID looks
        // verified, and none of them may be bound or rewritten here.
        if (handshake != null) server.pluginManager.registerEvents(premium, this)
        // Behind a proxy these are its commands.
        val premiumCommands = if (settings.premiumAutologin && !server.serverConfig.isProxyEnabled && !server.onlineMode) {
            listOf("premium" to true, "cracked" to false)
        } else emptyList()
        premiumCommands.forEach { (name, on) ->
            registry.register(name, emptyList()) { sender, args -> premium.command(sender, on, args) }
        }
        val actions = AdminActions(auth, administration, captcha, ::reload, { type -> copy(users, type) }, databaseType, attackMode)
        val accounts = AccountMenus(auth, actions)
        val scriptMenus = ScriptMenus(auth, actions)
        val configMenus = ConfigMenus(auth, actions, config, ::reload) { checkNotNull(this.configMenus) }
        this.configMenus = configMenus
        val panel = AdminMenus(auth, actions, accounts, configMenus, scriptMenus)
        accounts.admin = panel
        configMenus.back = panel::open
        configMenus.lobby = accounts::openSpawn
        AdminCommand(auth, actions, accounts, scriptMenus, configMenus, registry).register()
        commands = listOf(
            settings.register, settings.login, settings.changePassword, settings.pin, settings.captcha, settings.admin,
        ).map { it.name } + premiumCommands.map { it.first }
        server.pluginManager.registerEvents(
            BlockListener(state, authCommands::allows, settings.blockedActions, { message ->
                looksLikeTypedPassword(
                    message,
                    login = settings.login.all.toSet(),
                    register = settings.register.all.toSet(),
                    other = settings.changePassword.all.toSet(),
                    minLength = settings.passwordLength.first,
                    pin = settings.pin.all.toSet(),
                    admin = settings.admin.all.toSet(),
                )
            }, pinMenu::owns, captcha::holds) { player -> auth.messages.send(player, "warning.password-in-chat") },
            this,
        )
        // Enabled or reloaded with players inside.
        server.onlinePlayers.filterNot { state.isAuthenticated(it.uniqueId) }
            .forEach { connections.welcome(it, resume = false) }
        server.onlinePlayers.filter { state.isAuthenticated(it.uniqueId) }.forEach(auth.extensions::resume)
    }

    private fun backendGate(settings: Settings, mode: AttackModeStore) =
        if (server.serverConfig.isProxyEnabled) null else attackGate(settings.attack, mode, logger::warning)

    // Behind a proxy the addresses are checked there, before they get here.
    private fun backendAntiVpn() = antiVpn(config, logger::warning)?.let {
        if (!server.serverConfig.isProxyEnabled) return@let it
        logger.info("Behind a proxy: the AntiVPN check is made by SuperAuth on the proxy")
        null
    }

    private fun copy(users: UserRepository, type: String): Pair<Int, Int> =
        openDatabase(this, config, dataFolder, type).use { copyUsers(users, UserRepository(it)) }
}
