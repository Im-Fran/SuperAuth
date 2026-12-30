package cl.franciscosolis.superauth.server.guis.auth

import cl.franciscosolis.superauth.global.users.AuthMethod
import cl.franciscosolis.superauth.server.Attempt
import cl.franciscosolis.superauth.server.Field
import cl.franciscosolis.superauth.server.ServerAuth
import cl.franciscosolis.superauth.server.ip
import kotlin.time.Duration.Companion.seconds
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

/** A login takes passwords from when `password.max-length` allowed longer ones. */
fun passwordFieldLength(login: Boolean, max: Int): Int = if (login) maxOf(max, LONGEST_PASSWORD) else max

private const val LONGEST_PASSWORD = 256

/** The native dialog that registers or logs in. It cannot be dismissed, only answered or left. */
class DialogPrompt(private val auth: ServerAuth) {

    /** Shows the dialog, with [error] as its text when the previous answer did not work. */
    fun open(player: Player, registered: Boolean, error: Component? = null) {
        if (auth.state.isAuthenticated(player.uniqueId)) return
        fun text(key: String) = auth.messages.get(key, player)
        val length = passwordFieldLength(registered, auth.settings.passwordLength.last)
        val title = text(if (registered) "dialog.login" else "dialog.register")
        val fields = buildList {
            add(Field("password", text("dialog.password"), length))
            if (!registered) add(Field("confirmation", text("dialog.confirmation"), length))
        }
        auth.platform.form(
            player,
            title,
            fields,
            body = error,
            submit = text(if (registered) "dialog.submit-login" else "dialog.submit-register"),
            cancel = text("button.disconnect"),
            timeout = auth.settings.maxTime.coerceAtLeast(1.seconds),
            closeable = false,
            onCancel = { auth.platform.kick(player, text("kick.disconnected")) },
            onFailure = { open(player, registered, text("error.failed")) },
        ) { values ->
            val name = player.name
            val ip = player.ip
            val password = values.getValue("password")
            val confirmation = if (registered) password else values.getValue("confirmation")
            auth.submit(
                player,
                if (registered) "login.success" else "register.success",
                { if (registered) login(name, password, ip) else register(name, password, confirmation, ip, AuthMethod.DIALOG) },
                attempt = if (registered) Attempt.LOGIN else Attempt.REGISTER,
            ) { key, placeholders ->
                val known = when (key) {
                    "error.already-registered" -> true
                    "error.not-registered" -> false
                    else -> registered
                }
                open(player, known, auth.messages.get(key, player, placeholders))
            }
        }
    }
}
