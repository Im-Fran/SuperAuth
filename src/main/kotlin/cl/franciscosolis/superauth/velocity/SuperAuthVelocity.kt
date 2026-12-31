package cl.franciscosolis.superauth.velocity

import cl.franciscosolis.superauth.global.network.Passes
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.database.Database
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.modules.translations.Translations
import cl.franciscosolis.simplecoreapi.modules.translations.TranslationsModule
import cl.franciscosolis.simplecoreapi.velocity.modules.command.CommandModule
import cl.franciscosolis.simplecoreapi.velocity.modules.files.yaml
import cl.franciscosolis.simplecoreapi.velocity.modules.messaging.MessagingModule
import cl.franciscosolis.simplecoreapi.velocity.modules.text.TextModule
import cl.franciscosolis.simplecoreapi.velocity.modules.translations.open
import cl.franciscosolis.superauth.global.attack.AttackGate
import cl.franciscosolis.superauth.global.attack.AttackModeStore
import cl.franciscosolis.superauth.global.attack.attackGate
import cl.franciscosolis.superauth.global.openDatabase
import cl.franciscosolis.superauth.global.premium.PremiumRequests
import cl.franciscosolis.superauth.global.users.UserRepository
import cl.franciscosolis.superauth.global.vpnblocker.AntiVpn
import cl.franciscosolis.superauth.global.vpnblocker.antiVpn
import cl.franciscosolis.superauth.proxy.PROXY_TEXTS
import cl.franciscosolis.superauth.proxy.ProxyAuth
import cl.franciscosolis.superauth.proxy.ProxySettings
import cl.franciscosolis.superauth.proxy.authServerProblem
import com.google.inject.Inject
import com.velocitypowered.api.command.CommandSource
import com.velocitypowered.api.event.EventTask
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.command.CommandExecuteEvent
import com.velocitypowered.api.event.connection.DisconnectEvent
import com.velocitypowered.api.event.connection.PostLoginEvent
import com.velocitypowered.api.event.connection.PreLoginEvent
import com.velocitypowered.api.event.player.PlayerChooseInitialServerEvent
import com.velocitypowered.api.event.player.ServerPreConnectEvent
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent
import com.velocitypowered.api.plugin.annotation.DataDirectory
import com.velocitypowered.api.proxy.Player
import com.velocitypowered.api.proxy.ProxyServer
import java.nio.file.Path
import java.util.Locale
import kotlin.jvm.optionals.getOrNull
import net.kyori.adventure.text.Component
import org.slf4j.Logger

/** Proxy side: premium mode. It shares the database with the backend servers, so it needs MySQL. */
class SuperAuthVelocity @Inject constructor(
    private val server: ProxyServer,
    private val logger: Logger,
    @param:DataDirectory private val dataDirectory: Path,
) {

    private lateinit var settings: ProxySettings
    private lateinit var database: Database
    private lateinit var auth: ProxyAuth
    private lateinit var translations: Translations
    private var antiVpn: AntiVpn? = null
    private lateinit var passes: Passes
    private lateinit var gate: AttackGate

    @Subscribe
    fun onInitialize(event: ProxyInitializeEvent) {
        // Without this proxy premium players would get in with their offline UUID and lose sight of their things.
        runCatching(::start).onFailure {
            logger.error("SuperAuth could not start, shutting the proxy down", it)
            server.shutdown()
        }
    }

    private fun start() {
        val config = requireModule<FilesModule>().yaml(this, "config.yml", ProxySettings.DEFAULTS)
        settings = ProxySettings(config)
        antiVpn = antiVpn(config, logger::warn)
        database = openDatabase(this, config, dataDirectory.toFile())
        auth = ProxyAuth(UserRepository(database), PremiumRequests(database))
        passes = Passes(database)
        gate = attackGate(settings.attack, AttackModeStore(database), logger::warn)
        translations = requireModule<TranslationsModule>().open(this, PROXY_TEXTS, settings.language ?: Locale.ENGLISH)
        authServerProblem(settings.authServer, server.allServers.map { it.serverInfo.name })?.let { error(it) }
        requireModule<MessagingModule>().listen(this, "auth") { source, _ ->
            if (source.serverInfo.name == settings.authServer) auth.authenticate(source.player)
        }
        listOf("premium" to true, "cracked" to false).forEach { (name, premium) ->
            requireModule<CommandModule>().registerCommand(this, name) { source, args -> change(source, name, premium, args) }
        }
    }

    @Subscribe(priority = LAST)
    fun onPreLogin(event: PreLoginEvent): EventTask = EventTask.async {
        if (!event.result.isAllowed) return@async
        val address = event.connection.remoteAddress.address
        val queued = runCatching {
            val online = server.allPlayers.map { it.username to it.remoteAddress.address }
            auth.underAttack(gate, event.username, address, online, settings.attack.queueTime.inWholeSeconds)
        }.getOrElse {
            logger.error("Could not check {}", event.username, it)
            "kick.unavailable" to emptyMap()
        }
        if (queued != null) {
            event.result = PreLoginEvent.PreLoginComponentResult.denied(text(null, queued.first, queued.second))
            return@async
        }
        if (antiVpn?.blocks(address)?.join() == true) {
            event.result = PreLoginEvent.PreLoginComponentResult.denied(text(null, "kick.vpn"))
            return@async
        }
        runCatching {
            server.getPlayer(event.username).ifPresent { holder ->
                if (auth.mayEvict(holder, event.username, address)) holder.disconnect(text(holder, "kick.replaced"))
            }
            auth.preLogin(event.username, address.hostAddress)
        }
            .onSuccess { if (it) event.result = PreLoginEvent.PreLoginComponentResult.forceOnlineMode() }
            .onFailure {
                logger.error("Could not check {}", event.username, it)
                event.result = PreLoginEvent.PreLoginComponentResult.denied(text(null, "kick.unavailable"))
            }
    }

    // The proxy waits for this before it connects them, so the backend already reads them as premium.
    @Subscribe
    fun onPostLogin(event: PostLoginEvent): EventTask = EventTask.async {
        val player = event.player
        auth.forget(player)
        runCatching { auth.postLogin(player.username, player.uniqueId.takeIf { player.isOnlineMode }) }
            .onFailure { logger.error("Could not save the premium mode of {}", player.username, it) }
    }

    @Subscribe
    fun onDisconnect(event: DisconnectEvent) {
        val name = event.player.username
        gate.left(name)
        val played = auth.forget(event.player) ?: return
        database.async { auth.played(name, played) }.whenComplete { _, error ->
            if (error != null) logger.error("Could not save the time played by {}", name, error)
        }
    }

    @Subscribe(priority = LAST)
    fun onInitialServer(event: PlayerChooseInitialServerEvent) {
        val only = settings.authServer ?: return
        server.getServer(only).ifPresent(event::setInitialServer)
    }

    @Subscribe(priority = LAST)
    fun onPreConnect(event: ServerPreConnectEvent): EventTask? {
        val target = event.result.server.getOrNull() ?: return null
        val player = event.player
        if (!auth.mayConnect(player, target.serverInfo.name, settings.authServer)) {
            event.result = ServerPreConnectEvent.ServerResult.denied()
            return null
        }
        if (!player.currentServer.isPresent || !auth.isAuthenticated(player)) return null
        // So that the server they go to does not ask again. They leave once it is written.
        val issued = database.async { passes.issue(player.username, player.remoteAddress.address.hostAddress) }
        return EventTask.resumeWhenComplete(issued.whenComplete { _, error ->
            if (error != null) logger.error("Could not send {} with a pass", player.username, error)
        })
    }

    // The backend, which filters them, gets every command of an unauthenticated player.
    @Subscribe(priority = LAST)
    fun onCommand(event: CommandExecuteEvent) {
        val player = event.commandSource as? Player ?: return
        if (!auth.isAuthenticated(player)) event.result = CommandExecuteEvent.CommandResult.forwardToServer()
    }

    private fun change(source: CommandSource, command: String, premium: Boolean, args: Array<String>) {
        val player = source as? Player ?: return say(source, "proxy.players-only")
        if (settings.requirePermission && !player.hasPermission("superauth.$command")) return say(player, "proxy.no-permission")
        val confirmed = args.singleOrNull().equals("confirm", ignoreCase = true)
        val ip = player.remoteAddress.address.hostAddress
        database.async { auth.change(player, player.username, ip, premium, confirmed) }.whenComplete { reply, error ->
            when {
                error != null -> {
                    logger.error("Could not change the mode of {}", player.username, error)
                    say(player, "proxy.failed")
                }
                reply.kick -> player.disconnect(text(player, reply.key))
                else -> say(player, reply.key)
            }
        }
    }

    private fun text(viewer: CommandSource?, key: String, values: Map<String, String> = emptyMap()): Component =
        requireModule<TextModule>().translate(translations, viewer?.takeIf { settings.language == null } ?: server.consoleCommandSource, key, values)

    private fun say(viewer: CommandSource, key: String) = viewer.sendMessage(text(viewer, key))

    private companion object {
        /** After every other plugin, so that nobody undoes a refusal. */
        const val LAST: Short = Short.MIN_VALUE
    }
}
