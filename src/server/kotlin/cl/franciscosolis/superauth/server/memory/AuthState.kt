package cl.franciscosolis.superauth.server.memory

import cl.franciscosolis.superauth.global.users.AuthMethod
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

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

    private val turns = ConcurrentHashMap<UUID, Long>()
    private val nextTurn = AtomicLong()

    /** For the timers of who is being asked to authenticate: a new one puts an end to the earlier ones. */
    fun newTurn(id: UUID): Long = nextTurn.incrementAndGet().also { turns[id] = it }

    fun isTurn(id: UUID, turn: Long): Boolean = turns[id] == turn

    fun forget(id: UUID) {
        turns -= id
        authenticated -= id
        busy -= id
        solved -= id
        told -= id
        profiles -= id
    }
}
