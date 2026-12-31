package cl.franciscosolis.superauth.server.memory

import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** What a verified login does to an account. */
enum class Binding { BIND, KEEP, REFUSE }

/**
 * [stored] is the Mojang account of the account here, and [mojang] who logged in. An account is only
 * made premium if its owner [asked]: who just owns the name in Mojang must not take it over.
 */
fun binding(stored: UUID?, mojang: UUID, asked: () -> Boolean): Binding = when {
    stored == mojang -> Binding.KEEP
    stored == null && asked() -> Binding.BIND
    else -> Binding.REFUSE
}

/** Far longer than a login takes. */
private val ASKED_TIME = 1.minutes

/** The profile property that carries a proof from the login to the join of the same connection. */
const val PROOF_PROPERTY = "superauth_verified"

/**
 * Who Mojang verified, between the moment they are and the moment they join. On an offline server
 * the UUID a connection arrives with is derived from the name (version 3): only Mojang's are random
 * (version 4). The proof travels in the profile of that connection, which no client can write, so
 * nobody else with the same name or address can use it. Thread-safe.
 */
class VerifiedLogins(private val time: TimeSource = TimeSource.Monotonic) {

    private val proofs = ConcurrentHashMap<String, Pair<UUID, TimeMark>>()
    /** Requests of `/premium` that are being verified, and since when. */
    private val asking = ConcurrentHashMap<Pair<String, String>, TimeMark>()

    /** The proof for a connection that arrives with [uuid], or `null` if Mojang did not verify it. */
    fun prove(uuid: UUID): String? {
        if (uuid.version() != 4) return null
        proofs.values.removeAll { it.second.elapsedNow() >= ASKED_TIME }
        val proof = UUID.randomUUID().toString()
        proofs[proof] = uuid to time.markNow()
        return proof
    }

    /** Who [proof] stands for. It counts once. */
    fun take(proof: String?): UUID? =
        proof?.let(proofs::remove)?.takeIf { it.second.elapsedNow() < ASKED_TIME }?.first

    /** [name] is being verified from [ip] because they asked to be. */
    fun asked(name: String, ip: String) {
        asking.values.removeAll { it.elapsedNow() >= ASKED_TIME }
        asking[name.lowercase(Locale.ROOT) to ip] = time.markNow()
    }

    /** Whether they did, just now. It counts once. */
    fun takeAsked(name: String, ip: String): Boolean =
        asking.remove(name.lowercase(Locale.ROOT) to ip)?.let { it.elapsedNow() < ASKED_TIME } == true
}
