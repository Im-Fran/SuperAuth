package cl.franciscosolis.superauth.paper

import cl.franciscosolis.superauth.auth.AuthMethod
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** What the database said about a connected player. */
data class Profile(val registered: Boolean, val method: AuthMethod?, val premium: Boolean)

/** Who is authenticated, and who has a password being checked. Thread-safe. */
class AuthState {

    val profiles = ConcurrentHashMap<UUID, Profile>()
    private val told: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

    /** Whether the proxy was told that this player authenticated. */
    fun proxyKnows(id: UUID): Boolean = id in told

    fun tellProxy(id: UUID) {
        told += id
    }

    private val authenticated: MutableSet<UUID> = ConcurrentHashMap.newKeySet()
    private val busy: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

    private val solved: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

    /** Nobody may try a password before this. */
    fun captchaPassed(id: UUID): Boolean = id in solved

    fun passCaptcha(id: UUID) {
        solved += id
    }

    fun isAuthenticated(id: UUID): Boolean = id in authenticated

    fun authenticate(id: UUID) {
        authenticated += id
    }

    /** `false` if an operation of this player is already running. */
    fun begin(id: UUID): Boolean = busy.add(id)

    fun end(id: UUID) {
        busy -= id
    }

    fun forget(id: UUID) {
        authenticated -= id
        busy -= id
        solved -= id
        told -= id
        profiles -= id
    }
}
