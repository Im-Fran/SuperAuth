package cl.franciscosolis.superauth.global.premium

import cl.franciscosolis.superauth.global.users.UserRepository

/** The key of a message for the player, and whether they have to reconnect. */
data class Reply(val key: String, val kick: Boolean = false)

/** `/premium` and `/cracked`, for who is already authenticated, on the proxy or on a server. Blocks. */
fun changePremium(
    users: UserRepository,
    requests: PremiumRequests,
    name: String,
    ip: String,
    premium: Boolean,
    confirmed: Boolean,
): Reply {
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
