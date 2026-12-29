package cl.franciscosolis.superauth.server

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** One line of `actions.*` of the configuration. */
sealed interface Action {
    data class Message(val text: String) : Action
    data class Command(val line: String, val console: Boolean) : Action
    data class Teleport(val world: String, val x: Double, val y: Double, val z: Double, val yaw: Float, val pitch: Float) : Action
    data class Server(val name: String) : Action
    data class Wait(val time: Duration) : Action
    data object LastLocation : Action
    data class ResourcePack(val url: String, val sha1: String?) : Action
}

private val SHA1 = Regex("[0-9a-fA-F]{40}")

/** The action of a line `type value`, or `null` if it is not one. */
fun parseAction(line: String): Action? {
    val type = line.trim().substringBefore(' ').lowercase()
    val value = line.trim().substringAfter(' ', "").trim()
    if (type == "lastlocation") return Action.LastLocation.takeIf { value.isEmpty() }
    if (value.isEmpty()) return null
    val words = value.split(Regex("\\s+"))
    return when (type) {
        "msg" -> Action.Message(value)
        "cmd" -> Action.Command(value.removePrefix("/"), console = false)
        "console" -> Action.Command(value.removePrefix("/"), console = true)
        "server" -> Action.Server(value)
        "wait" -> value.toDoubleOrNull()?.takeIf { it > 0 && it <= 3600 }?.let { Action.Wait(it.seconds) }
        "resourcepack" -> {
            val sha1 = words.getOrNull(1)
            Action.ResourcePack(words[0], sha1).takeIf { words.size <= 2 && (sha1 == null || SHA1.matches(sha1)) }
        }
        "teleport" -> {
            val numbers = words.drop(1).map { it.toDoubleOrNull()?.takeIf(Double::isFinite) ?: return null }
            if (numbers.size !in 3..5) return null
            val (x, y, z) = numbers
            Action.Teleport(words[0], x, y, z, numbers.getOrElse(3) { 0.0 }.toFloat(), numbers.getOrElse(4) { 0.0 }.toFloat())
        }
        else -> null
    }
}

/** The world and the five numbers of a saved place. The world's name may have spaces. */
fun parsePlace(text: String): Pair<String, List<Double>>? {
    val parts = text.split(' ')
    if (parts.size < 6) return null
    val numbers = parts.takeLast(5).map { it.toDoubleOrNull() ?: return null }
    return parts.dropLast(5).joinToString(" ") to numbers
}

private val VARIABLE = Regex("""\{([A-Za-z]+)}|%[A-Za-z0-9_\-]+%""")
private val LEGACY_CODE = Regex("§.")

/**
 * [text] with its variables named `{so}` and the value of each. PlaceholderAPI ones are asked to
 * [papi] one by one, so that what they return, which a player may control, is never part of the text
 * that gets parsed.
 */
fun resolve(text: String, known: Map<String, String>, papi: (String) -> String): Pair<String, Map<String, String>> {
    val values = mutableMapOf<String, String>()
    var placeholders = 0
    val template = VARIABLE.replace(text) { match ->
        val name = match.groupValues[1].lowercase()
        when {
            name.isEmpty() -> {
                val key = "papi${placeholders++}"
                values[key] = papi(match.value).replace(LEGACY_CODE, "")
                "{$key}"
            }
            name in known -> {
                values[name] = known.getValue(name)
                "{$name}"
            }
            else -> match.value
        }
    }
    return template to values
}

private val NAMED = Regex("""\{([a-z0-9]+)}""")
private val SAFE_ARGUMENT = Regex("""[A-Za-z0-9_.:\-]+""")

/**
 * [template] with [values] written in, for what is not formatted text: commands and server names.
 * In one pass, so that a value cannot pull in another one.
 */
fun fill(template: String, values: Map<String, String>): String =
    NAMED.replace(template) { values[it.groupValues[1]]?.replace('\n', ' ') ?: it.value }

/** Whether [value] may be part of a console command: one word, with nothing a command would read. */
fun isSafeArgument(value: String): Boolean = SAFE_ARGUMENT.matches(value)

/** [template] with its variables written as the `<tags>` that `TextModule.parse` replaces. */
fun asTags(template: String, values: Map<String, String>): String =
    values.keys.fold(template) { text, name -> text.replace("{$name}", "<$name>") }
