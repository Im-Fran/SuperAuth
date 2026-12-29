package cl.franciscosolis.superauth.auth

import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import java.net.InetAddress
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** What an administrator asked for with `/superauth attack`. */
enum class AttackMode { ON, OFF, AUTO }

/** What becomes of who tries to join. */
sealed interface Verdict {
    data object Allowed : Verdict
    /** Under attack, only accounts that have played get in. */
    data object Unknown : Verdict
    /** Their range is full: [position] in its queue. */
    data class Queued(val position: Int) : Verdict
}

data class AttackLimits(
    val autoPerMinute: Int,
    val autoTime: Duration,
    val minPlaytime: Duration,
    val maxOnline: Int,
    val maxPerMinute: Int,
    val queueTime: Duration,
)

val ATTACK_DEFAULTS: Map<String, Any> = mapOf(
    "attack.auto.connections-per-minute" to 60,
    "attack.auto.minutes" to 10,
    "attack.min-playtime-minutes" to 30,
    "attack.range.max-online" to 3,
    "attack.range.max-per-minute" to 5,
    "attack.queue-seconds" to 60,
)

fun attackLimits(config: YamlFile) = AttackLimits(
    autoPerMinute = config.getInt("attack.auto.connections-per-minute", 60).coerceAtLeast(1),
    autoTime = config.getInt("attack.auto.minutes", 10).minutes,
    minPlaytime = config.getInt("attack.min-playtime-minutes", 30).minutes,
    maxOnline = config.getInt("attack.range.max-online", 3).coerceAtLeast(1),
    maxPerMinute = config.getInt("attack.range.max-per-minute", 5).coerceAtLeast(1),
    queueTime = config.getInt("attack.queue-seconds", 60).coerceAtLeast(5).seconds,
)

/** How long someone admitted counts as inside before they show up as online. */
private val JOINING_TIME = 30.seconds
private val WINDOW = 1.minutes

/**
 * The "under attack" mode: who gets in, and the queue of each range of addresses (/24, or /64 of
 * IPv6). Thread-safe.
 */
class AttackGate(
    private val limits: AttackLimits,
    private val mode: () -> AttackMode,
    private val time: TimeSource = TimeSource.Monotonic,
) {

    private class Range {
        /** Admitted, by name. */
        val joining = mutableMapOf<String, TimeMark>()
        val entries = ArrayDeque<TimeMark>()
        /** Who is waiting and when they last tried, in the order they arrived. */
        val queue = LinkedHashMap<String, TimeMark>()

        fun empty() = joining.isEmpty() && entries.isEmpty() && queue.isEmpty()
    }

    private val ranges = mutableMapOf<String, Range>()
    private val connections = ArrayDeque<TimeMark>()
    private var lastFlood: TimeMark? = null

    /**
     * [playtime] of the account with [name], or `null` if there is none. [online] are the players
     * inside, with their addresses.
     */
    fun check(name: String, address: InetAddress, playtime: Duration?, online: List<Pair<String, InetAddress>>): Verdict {
        val asked = mode()
        synchronized(this) {
            // Counted whatever the mode: `auto` may be chosen in the middle of an attack.
            count()
            val active = asked == AttackMode.ON ||
                asked == AttackMode.AUTO && lastFlood?.let { it.elapsedNow() < limits.autoTime } == true
            if (!active) return Verdict.Allowed
            if (playtime == null || playtime < limits.minPlaytime) return Verdict.Unknown
            return admit(name.lowercase(Locale.ROOT), range(address), online)
        }
    }

    /** [name] is no longer joining: they left. */
    @Synchronized
    fun left(name: String) {
        val key = name.lowercase(Locale.ROOT)
        ranges.values.forEach { it.joining -= key }
    }

    private fun count() {
        connections.removeAll { it.elapsedNow() >= WINDOW }
        connections.addLast(time.markNow())
        if (connections.size >= limits.autoPerMinute) {
            lastFlood = time.markNow()
            connections.removeFirst()
        }
    }

    private fun admit(name: String, key: String, online: List<Pair<String, InetAddress>>): Verdict {
        prune()
        val range = ranges.getOrPut(key, ::Range)
        val inside = online.filter { range(it.second) == key }.map { it.first.lowercase(Locale.ROOT) }.toSet()
        val occupied = (inside + range.joining.keys - name).size
        val free = minOf(limits.maxOnline - occupied, limits.maxPerMinute - range.entries.size)
        val ahead = range.queue.keys.indexOf(name).takeIf { it >= 0 } ?: range.queue.size
        if (ahead >= free) {
            range.queue[name] = time.markNow()
            return Verdict.Queued(ahead + 1)
        }
        range.queue -= name
        range.joining[name] = time.markNow()
        range.entries.addLast(time.markNow())
        return Verdict.Allowed
    }

    private fun prune() {
        ranges.values.forEach { range ->
            range.joining.values.removeAll { it.elapsedNow() >= JOINING_TIME }
            range.entries.removeAll { it.elapsedNow() >= WINDOW }
            range.queue.values.removeAll { it.elapsedNow() >= limits.queueTime }
        }
        ranges.values.removeAll { it.empty() }
    }

    private fun range(address: InetAddress): String {
        val bytes = address.address
        return bytes.copyOf(if (bytes.size == 4) 3 else 8).joinToString(".")
    }
}
