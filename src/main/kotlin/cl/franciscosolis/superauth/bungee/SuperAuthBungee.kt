package cl.franciscosolis.superauth.bungee

import cl.franciscosolis.superauth.global.network.Passes
import cl.franciscosolis.simplecoreapi.bungee.modules.command.CommandModule
import cl.franciscosolis.simplecoreapi.bungee.modules.files.yaml
import cl.franciscosolis.simplecoreapi.bungee.modules.messaging.MessagingModule
import cl.franciscosolis.simplecoreapi.bungee.modules.text.TextModule
import cl.franciscosolis.simplecoreapi.bungee.modules.translations.open
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.database.Database
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.modules.translations.Translations
import cl.franciscosolis.simplecoreapi.modules.translations.TranslationsModule
import cl.franciscosolis.superauth.global.attack.AttackGate
import cl.franciscosolis.superauth.global.attack.AttackModeStore
import cl.franciscosolis.superauth.global.attack.attackGate
import cl.franciscosolis.superauth.global.openDatabase
import cl.franciscosolis.superauth.global.premium.PremiumRequests
import cl.franciscosolis.superauth.global.users.UserRepository
import cl.franciscosolis.superauth.global.vpnblocker.AntiVpn
import cl.franciscosolis.superauth.global.vpnblocker.antiVpn
import cl.franciscosolis.superauth.proxy.BUNGEE_TEXTS
import cl.franciscosolis.superauth.proxy.ProxyAuth
import cl.franciscosolis.superauth.proxy.ProxySettings
import cl.franciscosolis.superauth.proxy.authServerProblem
import java.net.InetSocketAddress
import java.util.Locale
import java.util.Optional
import java.util.concurrent.CompletableFuture
import java.util.logging.Level
import net.md_5.bungee.api.CommandSender
import net.md_5.bungee.api.chat.BaseComponent
import net.md_5.bungee.api.connection.ProxiedPlayer
import net.md_5.bungee.api.event.ChatEvent
import net.md_5.bungee.api.event.LoginEvent
import net.md_5.bungee.api.event.PlayerDisconnectEvent
import net.md_5.bungee.api.event.PostLoginEvent
import net.md_5.bungee.api.event.PreLoginEvent
import net.md_5.bungee.api.event.ServerConnectEvent
import net.md_5.bungee.api.plugin.Listener
import net.md_5.bungee.api.plugin.Plugin
import net.md_5.bungee.event.EventHandler
import net.md_5.bungee.event.EventPriority

/** Proxy side: premium mode. It shares the database with the backend servers, so it needs MySQL. */
class SuperAuthBungee : Plugin(), Listener {

    private lateinit var settings: ProxySettings
    private lateinit var database: Database
    private lateinit var auth: ProxyAuth
    private lateinit var translations: Translations
    private var antiVpn: AntiVpn? = null
    private lateinit var passes: Passes
    private lateinit var gate: AttackGate

    override fun onEnable() {
        // Without this proxy premium players would get in with their offline UUID and lose sight of their things.
        runCatching(::start).onFailure {
            logger.log(Level.SEVERE, "SuperAuth could not start, shutting the proxy down", it)
            proxy.stop()
        }
    }

    private fun start() {
        val config = requireModule<FilesModule>().yaml(this, "config.yml", ProxySettings.DEFAULTS)
        settings = ProxySettings(config)
        antiVpn = antiVpn(config, logger::warning)
        database = openDatabase(this, config, dataFolder)
        auth = ProxyAuth(UserRepository(database), PremiumRequests(database))
        passes = Passes(database)
        gate = attackGate(settings.attack, AttackModeStore(database), logger::warning)
        translations = requireModule<TranslationsModule>().open(this, BUNGEE_TEXTS, settings.language ?: Locale.ENGLISH)
        authServerProblem(settings.authServer, proxy.servers.keys)?.let { error(it) }
        proxy.pluginManager.registerListener(this, this)
        requireModule<MessagingModule>().listen(this, "auth") { player, source, _ ->
            if (source.info.name == settings.authServer) auth.authenticate(player)
        }
        listOf("premium" to true, "cracked" to false).forEach { (name, premium) ->
            requireModule<CommandModule>().registerCommand(this, name) { sender, args -> change(sender, name, premium, args) }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    fun onPreLogin(event: PreLoginEvent) {
        if (event.isCancelled) return
        val connection = event.connection
        val address = (connection.socketAddress as InetSocketAddress).address
        event.registerIntent(this)
        database.async {
            val online = proxy.players.map { it.name to (it.socketAddress as InetSocketAddress).address }
            Optional.ofNullable(auth.underAttack(gate, connection.name, address, online, settings.attack.queueTime.inWholeSeconds))
        }.thenCompose { queued ->
            val refused = queued.orElse(null)
            if (refused != null) return@thenCompose CompletableFuture.completedFuture(refused)
            (antiVpn?.blocks(address) ?: CompletableFuture.completedFuture(false))
                .thenApply { vpn -> ("kick.vpn" to emptyMap<String, String>()).takeIf { vpn } }
        }.thenCompose { refused ->
            if (refused != null) {
                event.setReason(text(null, refused.first, refused.second))
                event.isCancelled = true
                CompletableFuture.completedFuture(false)
            } else {
                database.async {
                    proxy.getPlayer(connection.name)?.let { holder ->
                        if (auth.mayEvict(holder, connection.name, address)) {
                            holder.disconnect(text(holder, "kick.replaced"))
                        }
                    }
                    auth.preLogin(connection.name, address.hostAddress)
                }
            }
        }.whenComplete { online, error ->
            if (error != null) {
                logger.log(Level.SEVERE, "Could not check ${connection.name}", error)
                event.setReason(text(null, "kick.unavailable"))
                event.isCancelled = true
            } else if (online) {
                connection.isOnlineMode = true
            }
            event.completeIntent(this)
        }
    }

    // LoginEvent rather than PostLoginEvent: the login waits, so the backend already reads them as premium.
    @EventHandler
    fun onLogin(event: LoginEvent) {
        if (event.isCancelled) return
        val connection = event.connection
        event.registerIntent(this)
        database.async { auth.postLogin(connection.name, connection.uniqueId.takeIf { connection.isOnlineMode }) }.whenComplete { _, error ->
            if (error != null) logger.log(Level.SEVERE, "Could not save the premium mode of ${connection.name}", error)
            event.completeIntent(this)
        }
    }

    @EventHandler
    fun onPostLogin(event: PostLoginEvent) = auth.forget(event.player)

    @EventHandler
    fun onDisconnect(event: PlayerDisconnectEvent) {
        val name = event.player.name
        gate.left(name)
        val played = auth.forget(event.player) ?: return
        database.async { auth.played(name, played) }.whenComplete { _, error ->
            if (error != null) logger.log(Level.SEVERE, "Could not save the time played by $name", error)
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    fun onConnect(event: ServerConnectEvent) {
        if (event.isCancelled) return
        val player = event.player
        val only = settings.authServer
        if (player.server == null && only != null && !auth.isAuthenticated(player)) proxy.getServerInfo(only)?.let(event::setTarget)
        if (!auth.mayConnect(player, event.target.name, only)) {
            event.isCancelled = true
        } else if (player.server != null && auth.isAuthenticated(player)) {
            // So that the server they go to does not ask again.
            val ip = (player.socketAddress as InetSocketAddress).address.hostAddress
            database.async { passes.issue(player.name, ip) }.whenComplete { _, error ->
                if (error != null) logger.log(Level.SEVERE, "Could not send ${player.name} with a pass", error)
            }
        }
    }

    // The proxy's own commands are refused; the rest go to the backend, which filters them.
    @EventHandler(priority = EventPriority.HIGHEST)
    fun onChat(event: ChatEvent) {
        val player = event.sender as? ProxiedPlayer ?: return
        if (event.isProxyCommand && !auth.isAuthenticated(player)) {
            event.isCancelled = true
            say(player, "proxy.not-authenticated")
        }
    }

    private fun change(sender: CommandSender, command: String, premium: Boolean, args: Array<String>) {
        val player = sender as? ProxiedPlayer ?: return say(sender, "proxy.players-only")
        if (settings.requirePermission && !player.hasPermission("superauth.$command")) return say(player, "proxy.no-permission")
        val confirmed = args.singleOrNull().equals("confirm", ignoreCase = true)
        val ip = (player.socketAddress as InetSocketAddress).address.hostAddress
        database.async { auth.change(player, player.name, ip, premium, confirmed) }.whenComplete { reply, error ->
            when {
                error != null -> {
                    logger.log(Level.SEVERE, "Could not change the mode of ${player.name}", error)
                    say(player, "proxy.failed")
                }
                reply.kick -> player.disconnect(text(player, reply.key))
                else -> say(player, reply.key)
            }
        }
    }

    private fun text(viewer: CommandSender?, key: String, values: Map<String, String> = emptyMap()): BaseComponent =
        requireModule<TextModule>().translate(translations, viewer?.takeIf { settings.language == null } ?: proxy.console, key, values)

    private fun say(viewer: CommandSender, key: String) = viewer.sendMessage(text(viewer, key))
}
