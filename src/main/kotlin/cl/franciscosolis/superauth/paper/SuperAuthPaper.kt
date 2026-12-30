package cl.franciscosolis.superauth.paper

import cl.franciscosolis.superauth.paper.premium.Handshake
import cl.franciscosolis.superauth.paper.premium.PremiumLogin
import cl.franciscosolis.superauth.paper.premium.ProfileCache
import cl.franciscosolis.superauth.server.PremiumContext
import cl.franciscosolis.superauth.server.ServerPlatform
import cl.franciscosolis.superauth.server.SuperAuthPlugin
import java.util.concurrent.CompletableFuture
import java.util.logging.Level

/** Backend side on Paper, which adds premium mode without a proxy and faces in the player list. */
class SuperAuthPaper : SuperAuthPlugin() {

    override val platform: ServerPlatform by lazy { PaperPlatform(this) }

    /** `null` if it cannot be had here: behind a proxy, in online mode, or on a Paper that changed. */
    private var handshake: Handshake? = null
    private var profiles: ProfileCache? = null
    private var premium: PremiumLogin? = null
    private var tabHeads: TabHeads? = null

    override fun install() {
        // First: what listens for verified logins is only registered if there can be any.
        installHandshake()
        installTabHeads()
    }

    override fun uninstall() {
        runCatching { handshake?.uninstall() }
        runCatching { tabHeads?.uninstall() }
    }

    // Nobody is verified without it, and nobody gets in without a password unless verified.
    private fun installHandshake() {
        if (platform.behindProxy || server.onlineMode) return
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

    override fun startPremium(context: PremiumContext): List<String> {
        val auth = context.auth
        val premium = PremiumLogin(auth, context.database, context.users, context.requests, context.verified) {
            profiles?.forget(it)
        }.also { this.premium = it }
        // Only where this plugin does the verifying: behind a proxy or in online mode every UUID looks
        // verified, and none of them may be bound or rewritten here.
        if (handshake != null) server.pluginManager.registerEvents(premium, this)
        // Behind a proxy these are its commands.
        if (!auth.settings.premiumAutologin || platform.behindProxy || server.onlineMode) return emptyList()
        return listOf("premium" to true, "cracked" to false).map { (name, on) ->
            context.registry.register(name, emptyList()) { sender, args -> premium.command(sender, on, args) }
            name
        }
    }
}
