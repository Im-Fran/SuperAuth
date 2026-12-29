package cl.franciscosolis.superauth.paper

import cl.franciscosolis.superauth.auth.PremiumRequests
import cl.franciscosolis.superauth.auth.Reply
import cl.franciscosolis.superauth.auth.UserRepository
import cl.franciscosolis.superauth.auth.changePremium
import cl.franciscosolis.simplecoreapi.modules.database.Database
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.AsyncPlayerPreLoginEvent
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.logging.Level

/** Premium mode on a server without a proxy: whose account it is is asked to Mojang. */
class PremiumLogin(
    private val auth: PaperAuth,
    private val database: Database,
    private val users: UserRepository,
    private val requests: PremiumRequests,
    private val verified: VerifiedLogins,
) : Listener {

    /** Called off the thread of the connection; a pending request counts only once. */
    fun mustVerify(name: String, ip: String): CompletableFuture<Boolean> =
        if (!auth.settings.premiumAutologin) CompletableFuture.completedFuture(false)
        else database.async { users.find(name)?.let { it.premium || requests.consume(name, ip) } == true }

    // First: everyone else has to see the UUID the player keeps.
    @EventHandler(priority = EventPriority.LOWEST)
    fun onPreLogin(event: AsyncPlayerPreLoginEvent) {
        val mojang = verified.arrived(event.name, event.address, event.uniqueId) ?: return
        runCatching {
            val user = users.find(event.name)
            when (user?.premiumUuid) {
                null -> if (user != null) users.setPremium(user.name, mojang)
                mojang -> Unit
                // The name belongs to another Mojang account now.
                else -> return refuse(event, "kick.premium-mismatch")
            }
            // Their own UUID stays: inventory, permissions and everything else hang from it.
            val offline = UUID.nameUUIDFromBytes("OfflinePlayer:${event.name}".toByteArray())
            val profile = Bukkit.createProfile(offline, event.name)
            profile.setProperties(event.playerProfile.properties)
            event.playerProfile = profile
        }.onFailure {
            auth.plugin.logger.log(Level.SEVERE, "Could not check ${event.name}", it)
            refuse(event, "kick.unavailable")
        }
    }

    private fun refuse(event: AsyncPlayerPreLoginEvent, key: String) =
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, auth.messages.get(key))

    /** `/premium` and `/cracked`. */
    fun command(sender: CommandSender, premium: Boolean, args: Array<String>) {
        val player = sender as? Player ?: return auth.messages.send(sender, "error.players-only")
        if (!auth.state.isAuthenticated(player.uniqueId)) return auth.messages.send(player, "proxy.not-authenticated")
        val confirmed = args.singleOrNull().equals("confirm", ignoreCase = true)
        val name = player.name
        val ip = player.ip
        auth.global(player, { changePremium(users, requests, name, ip, premium, confirmed) }) { reply: Reply ->
            if (reply.kick) player.kick(auth.messages.get(reply.key, player)) else auth.messages.send(player, reply.key)
        }
    }
}
