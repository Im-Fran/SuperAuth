package cl.franciscosolis.superauth.server

import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import cl.franciscosolis.superauth.auth.ANTIVPN_DEFAULTS
import cl.franciscosolis.superauth.auth.ATTACK_DEFAULTS
import cl.franciscosolis.superauth.auth.AuthMethod
import cl.franciscosolis.superauth.auth.Limits
import cl.franciscosolis.superauth.auth.attackLimits
import cl.franciscosolis.superauth.auth.databaseDefaults
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** A command of `commands.<id>`: the name and aliases it is registered with. */
data class CommandName(val name: String, val aliases: List<String>) {
    val all: List<String> get() = (aliases + name).map { it.lowercase(Locale.ROOT) }
}

data class ActionLists(
    val beforeRegister: List<Action>,
    val beforeLogin: List<Action>,
    val afterRegister: List<Action>,
    val afterLogin: List<Action>,
)

/** The actions to block and the entries that name none. With any of those, everything is blocked. */
fun parseBlockedActions(configured: List<String>): Pair<Set<String>, List<String>> {
    val unknown = configured.filterNot { it.lowercase(Locale.ROOT) in Settings.BLOCKED_ACTIONS }
    val actions = if (unknown.isEmpty()) configured.map { it.lowercase(Locale.ROOT) } else Settings.BLOCKED_ACTIONS
    return actions.toSet() to unknown
}

/** The method named [configured], or the dialog if it names none. */
fun parseMethod(configured: String): AuthMethod =
    AuthMethod.entries.find { it.name.equals(configured, ignoreCase = true) } ?: AuthMethod.DIALOG

/** `config.yml`, read once. */
class Settings(config: YamlFile) {

    val language: Locale = Locale.forLanguageTag(config.getString("language", "en")!!)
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
    /** The method of new accounts. An account keeps the one it was registered with. */
    val method: AuthMethod = parseMethod(config.getString("auth.method", "dialog")!!)
    /** Only safe when nothing but the proxy can reach this server. */
    val premiumAutologin: Boolean = config.getBoolean("premium.autologin", false)
    val captchaEnabled: Boolean = config.getBoolean("captcha.enabled", true)
    /** Of asking for it when logging in. Registering always does. */
    val captchaProbability: Double = config.getDouble("captcha.login-probability", 1.0)
    val captchaAttempts: Int = config.getInt("captcha.attempts", 3).coerceAtLeast(1)
    val captcha = command(config, "captcha")
    val register = command(config, "register")
    val login = command(config, "login")
    val changePassword = command(config, "changepassword")
    val pin = command(config, "pin")
    val titles: Boolean = config.getBoolean("titles.enabled", true)
    /** The lines of `actions.*` that are not actions, to warn about. */
    val unknownActionLines = mutableListOf<String>()
    val actions = ActionLists(
        beforeRegister = actions(config, "before-register"),
        beforeLogin = actions(config, "before-login"),
        afterRegister = actions(config, "after-register"),
        afterLogin = actions(config, "after-login"),
    )
    val attack = attackLimits(config)
    val admin = command(config, "superauth")
    private val blocking = parseBlockedActions(config.getStringList("blocked-actions", BLOCKED_ACTIONS))
    val blockedActions: Set<String> = blocking.first
    val unknownActions: List<String> = blocking.second

    private fun actions(config: YamlFile, id: String): List<Action> =
        config.getStringList("actions.$id").mapNotNull { line ->
            parseAction(line).also { if (it == null) unknownActionLines += "actions.$id: $line" }
        }

    private fun command(config: YamlFile, id: String) = CommandName(
        config.getString("commands.$id.name", id)!!,
        config.getStringList("commands.$id.aliases"),
    )

    companion object {
        val BLOCKED_ACTIONS = listOf(
            "movement", "chat", "interact", "block-break", "block-place", "damage", "item-drop", "item-pickup", "inventory",
        )

        val DEFAULTS: Map<String, Any> = databaseDefaults("sqlite") + ANTIVPN_DEFAULTS + ATTACK_DEFAULTS + mapOf(
            "language" to "en",
            "password.min-length" to 8,
            "password.max-length" to 64,
            "attempts.max-per-ip" to 5,
            "attempts.lock-minutes" to 15,
            "attempts.max-per-account" to 20,
            "attempts.account-lock-minutes" to 60,
            "session.enabled" to true,
            "session.seconds" to 300,
            "auth.method" to "dialog",
            "auth.max-seconds" to 60,
            "auth.reminder-seconds" to 3,
            "ip.block-changes" to false,
            "premium.autologin" to false,
            "titles.enabled" to true,
            "tab.show-heads" to true,
            "actions.before-register" to emptyList<String>(),
            "actions.before-login" to emptyList<String>(),
            "actions.after-register" to emptyList<String>(),
            "actions.after-login" to emptyList<String>(),
            "captcha.enabled" to true,
            "captcha.login-probability" to 1.0,
            "captcha.attempts" to 3,
            "commands.captcha.name" to "captcha",
            "commands.captcha.aliases" to emptyList<String>(),
            "commands.register.name" to "register",
            "commands.register.aliases" to listOf("reg", "r"),
            "commands.login.name" to "login",
            "commands.login.aliases" to listOf("l"),
            "commands.changepassword.name" to "changepassword",
            "commands.changepassword.aliases" to emptyList<String>(),
            "commands.pin.name" to "pin",
            "commands.pin.aliases" to listOf("auth"),
            "commands.superauth.name" to "superauth",
            "commands.superauth.aliases" to listOf("sauth"),
            "blocked-actions" to BLOCKED_ACTIONS,
            // Set from the game: /superauth lobby.
            "auth-spawn" to "",
        )
    }
}
