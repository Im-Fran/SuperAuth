package cl.franciscosolis.superauth.spigot

import cl.franciscosolis.superauth.server.PremiumContext
import cl.franciscosolis.superauth.server.ServerPlatform
import cl.franciscosolis.superauth.server.SuperAuthPlugin


/**
 * Backend side on Spigot. Premium mode without a proxy and faces in the player list need Paper;
 * behind a proxy, premium mode works the same.
 */
class SuperAuthSpigot : SuperAuthPlugin() {

    override val platform: ServerPlatform by lazy { SpigotPlatform(this) }

    override fun startPremium(context: PremiumContext): List<String> {
        if (context.auth.settings.premiumAutologin && !platform.behindProxy && !server.onlineMode) {
            logger.warning("premium.autologin without a proxy needs Paper: premium players use their password")
        }
        return emptyList()
    }
}
