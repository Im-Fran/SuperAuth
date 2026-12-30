package cl.franciscosolis.superauth.global

import cl.franciscosolis.superauth.global.users.User
import java.net.InetAddress
import java.util.Locale

enum class JoinRefusal { BAD_NAME, ALREADY_ONLINE, WRONG_CASE }

private val NAME = Regex("[A-Za-z0-9_]{3,16}")
private const val NAMESPACE = "superauth:"
private const val SHORTEST_GUESS = 6
private val WHITESPACE = Regex("\\s+")

fun isValidName(name: String): Boolean = NAME.matches(name)

/** Why a connection as [name] must not get in, or `null` if it may. */
fun refuseJoin(name: String, online: Collection<String>, registeredName: String?): JoinRefusal? = when {
    !isValidName(name) -> JoinRefusal.BAD_NAME
    online.any { it.equals(name, ignoreCase = true) } -> JoinRefusal.ALREADY_ONLINE
    registeredName != null && registeredName != name -> JoinRefusal.WRONG_CASE
    else -> null
}

/**
 * Whether a connection from [address] may throw out who holds its name. Only the last address of
 * the account can, and nobody who authenticated: otherwise sitting on a name would keep its owner out.
 * From loopback every player may look the same, so it proves nothing.
 */
fun mayEvict(holderAuthenticated: Boolean, address: InetAddress, lastIp: String?): Boolean =
    !holderAuthenticated && !address.isLoopbackAddress && address.hostAddress == lastIp

/** Whether the command line [message] runs one of the [allowed] commands, compared by its exact name. */
fun isAllowedCommand(message: String, allowed: Set<String>): Boolean {
    if (!message.startsWith('/')) return false
    return message.drop(1).substringBefore(' ').lowercase(Locale.ROOT).removePrefix(NAMESPACE) in allowed
}

/**
 * Whether a chat [message] is an authentication command typed without the slash. The arguments are
 * the names and aliases of each command. A one letter alias is also a word people write, so it only
 * counts with what a password looks like after it: "r u there" is just chat.
 */
fun looksLikeTypedPassword(
    message: String,
    login: Set<String>,
    register: Set<String>,
    other: Set<String>,
    minLength: Int,
    pin: Set<String> = emptySet(),
    admin: Set<String> = emptySet(),
): Boolean {
    val words = message.trim().split(WHITESPACE)
    if (words.size < 2) return false
    val label = words[0].lowercase(Locale.ROOT)
    if (label in admin) return words.size >= 4 && words[1].equals("setpassword", ignoreCase = true)
    // Takes no password, but someone may still add their PIN to it.
    if (label in pin) return words.size == 2 && isPin(words[1])
    if (label.length > 1) return label in login || label in register || label in other
    // Not just the current minimum: an account may be older than a raise of it.
    val shortest = minOf(minLength, SHORTEST_GUESS)
    fun secret(word: String) = word.length >= shortest || isPin(word)
    return label in login && words.size == 2 && secret(words[1]) ||
        label in register && words.size == 3 && words[1] == words[2] ||
        label in other && words.size == 3 && secret(words[2])
}

/**
 * Whether a session may let someone in from [address] without a password. From loopback every player
 * may look the same (a proxy without IP forwarding), and an [operator] is too much to lose.
 */
fun mayResume(address: InetAddress, operator: Boolean): Boolean = !address.isLoopbackAddress && !operator

/**
 * Whether a player gets in without a password: the proxy had Mojang verify them, which shows in a
 * version 4 [uuid] (offline mode ones are version 3), and it is the account that turned premium mode
 * on. The name alone is not enough: it may belong to someone else by now.
 */
fun isPremiumLogin(enabled: Boolean, user: User?, uuid: java.util.UUID): Boolean =
    enabled && uuid.version() == 4 && user?.premiumUuid == uuid
