package cl.franciscosolis.superauth.global.users

import cl.franciscosolis.superauth.global.SessionStore
import cl.franciscosolis.superauth.global.premium.PremiumRequests

enum class PremiumRequest { QUEUED, NOT_REGISTERED, ALREADY_PREMIUM, NO_ADDRESS }

/** What an administrator does to the account of someone else. Every call blocks. */
class Administration(
    private val users: UserRepository,
    private val sessions: SessionStore,
    private val requests: PremiumRequests,
) {

    /** @return `false` if there was no such account. */
    fun unregister(name: String): Boolean = users.delete(name).also { sessions.close(name) }

    /**
     * Asks for premium mode in the name of [name]. It is not turned on here: the proxy has Mojang
     * verify their next connection from the last IP, so nobody is locked out by mistake.
     */
    fun requestPremium(name: String): PremiumRequest {
        val user = users.find(name) ?: return PremiumRequest.NOT_REGISTERED
        if (user.premium) return PremiumRequest.ALREADY_PREMIUM
        requests.request(name, user.lastIp ?: return PremiumRequest.NO_ADDRESS)
        return PremiumRequest.QUEUED
    }

    /** @return `false` if [name] was not in premium mode. */
    fun cracked(name: String): Boolean {
        val user = users.find(name)?.takeIf { it.premium } ?: return false
        users.setPremium(user.name, null)
        sessions.close(name)
        return true
    }
}

/** Adds the accounts of [from] that [to] does not have. Returns how many were copied and how many were there. */
fun copyUsers(from: UserRepository, to: UserRepository): Pair<Int, Int> {
    val (copied, kept) = from.all().partition(to::create)
    // The one field an account already there takes: it only ever protects more.
    kept.filter { it.staff }.forEach { to.markStaff(it.name) }
    return copied.size to kept.size
}
