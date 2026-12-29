package cl.franciscosolis.superauth.proxy

import cl.franciscosolis.superauth.auth.AttackGate
import cl.franciscosolis.superauth.auth.PremiumRequests
import cl.franciscosolis.superauth.auth.UserRepository
import cl.franciscosolis.superauth.auth.Verdict
import java.net.InetAddress
import java.util.Collections
import java.util.IdentityHashMap
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** The key of a message for the player, and whether they have to reconnect. */
data class Reply(val key: String, val kick: Boolean = false)

/**
 * What a proxy decides, the same on Velocity and BungeeCord. A connection is the player object of
 * the proxy, so that nothing is inherited by whoever connects next with the same name. [preLogin],
 * [postLogin] and [change] block.
 */
class ProxyAuth(private val users: UserRepository, private val requests: PremiumRequests) {

    /** Why [gate] does not let [name] in: a message and its values, or `null`. Blocks. */
    fun underAttack(
        gate: AttackGate,
        name: String,
        address: InetAddress,
        online: List<Pair<String, InetAddress>>,
        queueSeconds: Long,
    ): Pair<String, Map<String, String>>? =
        when (val verdict = gate.check(name, address, users.find(name)?.playtime, online)) {
            Verdict.Allowed -> null
            Verdict.Unknown -> "kick.attack-unknown" to emptyMap()
            is Verdict.Queued -> "kick.attack-queue" to mapOf("position" to "${verdict.position}", "seconds" to "$queueSeconds")
        }

    private val authenticated: MutableSet<Any> = Collections.synchronizedSet(Collections.newSetFromMap(IdentityHashMap()))

    /** Names Mojang is being asked about for the first time. */
    private val verifying: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Whether Mojang has to verify this connection. */
    fun preLogin(name: String, ip: String): Boolean {
        verifying -= key(name)
        val user = users.find(name) ?: return false
        if (user.premium) return true
        if (!requests.consume(name, ip)) return false
        verifying += key(name)
        return true
    }

    /** [mojang] is the UUID of the account Mojang verified, or `null` if it did not. */
    fun postLogin(name: String, mojang: UUID?) {
        if (verifying.remove(key(name)) && mojang != null) users.setPremium(name, mojang)
    }

    fun authenticate(connection: Any) {
        authenticated += connection
    }

    fun isAuthenticated(connection: Any): Boolean = connection in authenticated

    fun forget(connection: Any) {
        authenticated -= connection
    }

    /** `/premium` and `/cracked`. */
    fun change(connection: Any, name: String, ip: String, premium: Boolean, confirmed: Boolean): Reply {
        if (!isAuthenticated(connection)) return Reply("proxy.not-authenticated")
        val user = users.find(name) ?: return Reply("proxy.not-registered")
        return when {
            user.premium == premium -> Reply(if (premium) "proxy.already-premium" else "proxy.already-cracked")
            !confirmed -> Reply(if (premium) "premium.warning" else "cracked.warning")
            premium -> {
                requests.request(name, ip)
                Reply("premium.verify", kick = true)
            }
            else -> {
                users.setPremium(name, null)
                Reply("cracked.done", kick = true)
            }
        }
    }

    /**
     * Whether [connection] may go to the server [target] from [current], `null` when joining. Until
     * authenticated there is one server for it: [authServer], or else the first one it gets to.
     */
    fun mayConnect(connection: Any, current: String?, target: String, authServer: String?): Boolean =
        isAuthenticated(connection) ||
            if (authServer != null) target == authServer else current == null || current == target

    private fun key(name: String) = name.lowercase(Locale.ROOT)
}
