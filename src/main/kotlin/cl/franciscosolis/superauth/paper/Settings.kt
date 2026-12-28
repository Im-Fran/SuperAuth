package cl.franciscosolis.superauth.paper

import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import cl.franciscosolis.superauth.auth.Limits
import cl.franciscosolis.superauth.auth.databaseDefaults
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** A command of `commands.<id>`: the name and aliases it is registered with. */
data class CommandName(val name: String, val aliases: List<String>) {
    val all: List<String> get() = (aliases + name).map { it.lowercase(Locale.ROOT) }
}

/** `config.yml`, read once. */
class Settings(config: YamlFile) {

    val language: Locale = Locale.forLanguageTag(config.getString("language", "es")!!)
    val passwordLength: IntRange = config.getInt("password.min-length", 8)..config.getInt("password.max-length", 64)
    val limits = Limits(
        perIp = config.getInt("attempts.max-per-ip", 5),
        ipLock = config.getInt("attempts.lock-minutes", 15).minutes,
        perAccount = config.getInt("attempts.max-per-account", 20),
        accountLock = config.getInt("attempts.account-lock-minutes", 60).minutes,
    )
    val session: Duration =
        if (config.getBoolean("session.enabled", true)) config.getInt("session.seconds", 300).seconds else Duration.ZERO
    val maxTime: Duration = config.getInt("auth.max-seconds", 60).seconds
    val reminder: Duration = config.getInt("auth.reminder-seconds", 3).coerceAtLeast(1).seconds
    val blockIpChanges: Boolean = config.getBoolean("ip.block-changes", false)
    val register = command(config, "register")
    val login = command(config, "login")
    val changePassword = command(config, "changepassword")
    val blockedActions: Set<String> = config.getStringList("blocked-actions", BLOCKED_ACTIONS).toSet()

    private fun command(config: YamlFile, id: String) = CommandName(
        config.getString("commands.$id.name", id)!!,
        config.getStringList("commands.$id.aliases"),
    )

    companion object {
        val BLOCKED_ACTIONS = listOf(
            "movement", "chat", "interact", "block-break", "block-place", "damage", "item-drop", "item-pickup", "inventory",
        )

        val DEFAULTS: Map<String, Any> = databaseDefaults("sqlite") + mapOf(
            "language" to "es",
            "password.min-length" to 8,
            "password.max-length" to 64,
            "attempts.max-per-ip" to 5,
            "attempts.lock-minutes" to 15,
            "attempts.max-per-account" to 20,
            "attempts.account-lock-minutes" to 60,
            "session.enabled" to true,
            "session.seconds" to 300,
            "auth.max-seconds" to 60,
            "auth.reminder-seconds" to 3,
            "ip.block-changes" to false,
            "commands.register.name" to "register",
            "commands.register.aliases" to listOf("reg", "r"),
            "commands.login.name" to "login",
            "commands.login.aliases" to listOf("l"),
            "commands.changepassword.name" to "changepassword",
            "commands.changepassword.aliases" to emptyList<String>(),
            "blocked-actions" to BLOCKED_ACTIONS,
        )
    }
}
