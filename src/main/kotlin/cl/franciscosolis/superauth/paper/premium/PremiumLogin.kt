package cl.franciscosolis.superauth.paper.premium

import cl.franciscosolis.simplecoreapi.modules.database.Database
import cl.franciscosolis.superauth.global.premium.PremiumRequests
import cl.franciscosolis.superauth.global.premium.Reply
import cl.franciscosolis.superauth.global.premium.changePremium
import cl.franciscosolis.superauth.global.users.UserRepository
import cl.franciscosolis.superauth.server.ServerAuth
import cl.franciscosolis.superauth.server.ip
import cl.franciscosolis.superauth.server.memory.Binding
import cl.franciscosolis.superauth.server.memory.PROOF_PROPERTY
import cl.franciscosolis.superauth.server.memory.VerifiedLogins
import cl.franciscosolis.superauth.server.memory.binding
import com.destroystokyo.paper.profile.ProfileProperty
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.logging.Level
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.AsyncPlayerPreLoginEvent

/** Premium mode on a server without a proxy: whose account it is is asked to Mojang. */
class PremiumLogin(
    private val auth: ServerAuth,
    private val database: Database,
    private val users: UserRepository,
    private val requests: PremiumRequests,
    private val verified: VerifiedLogins,
    private val forgetSkin: (name: String) -> Unit,
) : Listener {

    /** Called off the thread of the connection; a pending request counts only once. */
    fun mustVerify(name: String, ip: String): CompletableFuture<Boolean> =
        if (!auth.settings.premiumAutologin) CompletableFuture.completedFuture(false)
        else database.async {
            val user = users.find(name) ?: return@async false
            if (user.premium) return@async true
            requests.consume(name, ip).also { if (it) verified.asked(name, ip) }
        }

    // First: everyone else has to see the UUID the player keeps.
    @EventHandler(priority = EventPriority.LOWEST)
    fun onPreLogin(event: AsyncPlayerPreLoginEvent) {
        val mojang = event.uniqueId
        // Paper would give who logs in now the skin of whoever was verified with this name before: only
        // who is verified has shown that it is theirs.
        val proof = verified.prove(mojang) ?: return forgetSkin(event.name)
        runCatching {
            val user = users.find(event.name)
            if (user != null) {
                when (binding(user.premiumUuid, mojang) { verified.takeAsked(user.name, event.address.hostAddress) }) {
                    Binding.BIND -> users.setPremium(user.name, mojang)
                    Binding.KEEP -> Unit
                    // Not asked for, or the name belongs to another Mojang account now.
                    Binding.REFUSE -> return refuse(event, "kick.premium-mismatch")
                }
            }
            // Their own UUID stays: inventory, permissions and everything else hang from it.
            val offline = UUID.nameUUIDFromBytes("OfflinePlayer:${event.name}".toByteArray())
            val profile = Bukkit.createProfile(offline, event.name)
            profile.setProperties(event.playerProfile.properties)
            profile.setProperty(ProfileProperty(PROOF_PROPERTY, proof))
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
