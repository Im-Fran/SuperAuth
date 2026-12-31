package cl.franciscosolis.superauth.server.guis.admin

import cl.franciscosolis.superauth.server.storage.Settings
import java.net.URI

/** The settings with a fixed list of values. */
val SETTING_CHOICES: Map<String, List<String>> = mapOf(
    "auth.method" to listOf("dialog", "gui", "commands"),
    "language" to listOf("auto", "en", "es"),
    "database.type" to listOf("sqlite", "mysql"),
)

private val RANGES: Map<String, IntRange> = mapOf(
    "password.min-length" to 1..256,
    "password.max-length" to 1..256,
    "auth.max-seconds" to 5..3600,
    "auth.reminder-seconds" to 1..3600,
    "session.seconds" to 0..2_592_000,
    "captcha.attempts" to 1..100,
    "database.port" to 1..65535,
    "attack.queue-seconds" to 5..3600,
    "attack.min-playtime-minutes" to 0..1_000_000,
    // Higher, and there would be no limit left to speak of.
    "attempts.max-per-ip" to 1..100,
    "attempts.max-per-account" to 1..1000,
)

private val ANY_COUNT = 1..1_000_000

private val COMMAND = Regex("[a-z0-9_-]{1,32}")

fun rangeOf(key: String): Pair<String, String> =
    if (Settings.DEFAULTS[key] is Double) "0" to "1" else (RANGES[key] ?: ANY_COUNT).let { "${it.first}" to "${it.last}" }

/**
 * [value] of the number [key] moved by [delta], kept within what [key] takes, or `null` if it cannot
 * move that way.
 */
fun stepSetting(key: String, value: kotlin.Number, delta: Double, current: (String) -> Any?): Any? {
    val next = if (Settings.DEFAULTS[key] is Double) {
        // Rounded: tenths added one by one drift.
        (kotlin.math.round((value.toDouble() + delta) * 100) / 100).coerceIn(0.0, 1.0).toString()
    } else {
        (value.toLong() + delta.toLong()).coerceIn((RANGES[key] ?: ANY_COUNT).let { it.first.toLong()..it.last.toLong() }).toString()
    }
    return parseSetting(key, next, current)?.takeIf { (it as kotlin.Number).toDouble() != value.toDouble() }
}

private fun words(typed: String) = typed.split(',').map { it.trim() }.filter { it.isNotEmpty() }

/**
 * What [typed] means for [key], or `null` if it cannot be. [current] reads the other settings.
 * Whatever passes here must not stop the plugin from starting: a reload that fails shuts the server
 * down.
 */
fun parseSetting(
    key: String,
    typed: String,
    current: (String) -> Any?,
    /** Whether the server has a command of this name. */
    taken: (String) -> Boolean = { false },
): Any? {
    val text = typed.trim()
    return when (Settings.DEFAULTS[key]) {
        is Boolean -> text.toBooleanStrictOrNull()
        is Int -> text.toIntOrNull()?.takeIf { number ->
            number in (RANGES[key] ?: ANY_COUNT) && when (key) {
                "password.min-length" -> number <= (current("password.max-length") as? Number ?: 64).toInt()
                "password.max-length" -> number >= (current("password.min-length") as? Number ?: 8).toInt()
                else -> true
            }
        }
        is Double -> text.toDoubleOrNull()?.takeIf { it in 0.0..1.0 }
        is List<*> -> words(text).takeIf { key.startsWith("commands.").not() }
            ?: words(text.lowercase()).takeIf { names -> names.all { isFreeCommand(key, it, current, taken) } }
        else -> when {
            key in SETTING_CHOICES -> text.lowercase().takeIf { it in SETTING_CHOICES.getValue(key) }
            key.startsWith("commands.") -> text.lowercase().takeIf { isFreeCommand(key, it, current, taken) }
            key == "antivpn.url" -> text.takeIf(::isWebAddress)
            // A password may start or end with a space. Saving the empty field keeps the one there is.
            key == "database.password" -> typed.ifEmpty { current(key)?.toString().orEmpty() }
            else -> text
        }
    }
}

private fun isWebAddress(text: String) = runCatching { URI(text) }.getOrNull()
    ?.let { it.scheme in setOf("http", "https") && !it.host.isNullOrBlank() } == true

/**
 * Whether [name] can be a command of [key]: well written, and of nothing else. The log filter hides
 * what is typed after the names of the password commands, so taking another's would hide its use.
 */
private fun isFreeCommand(key: String, name: String, current: (String) -> Any?, taken: (String) -> Boolean): Boolean {
    if (!COMMAND.matches(name)) return false
    val own = key.substringBeforeLast('.')
    // What this command is called already is known to the server, and is its own.
    val mine = listOf(current("$own.name")) + (current("$own.aliases") as? List<*>).orEmpty()
    if (mine.none { it.toString().equals(name, ignoreCase = true) } && taken(name)) return false
    return Settings.DEFAULTS.keys.filter { it.startsWith("commands.") && !it.startsWith("$own.") }.none {
        when (val value = current(it)) {
            is List<*> -> value.any { alias -> alias.toString().equals(name, ignoreCase = true) }
            else -> value.toString().equals(name, ignoreCase = true)
        }
    }
}

/** What anyone with the permission may change: nothing that bears on who gets in. */
private val HARMLESS = setOf("language", "titles.enabled", "tab.show-heads", "auth.reminder-seconds")

/**
 * Whether only an operator may change [key] from [old] to [new]: everything but what is known to be
 * harmless. A new setting is the operator's until listed.
 */
fun settingNeedsOperator(key: String, old: Any?, new: Any?): Boolean = when {
    key in HARMLESS -> false
    else -> true
}

/** What a menu shows of a password: its ends, or only its first character when it has less than 6. */
internal fun mask(secret: String): String = when {
    secret.isEmpty() -> "••••"
    secret.length < 6 -> "${secret.first()}••••"
    else -> "${secret.first()}••••${secret.last()}"
}
