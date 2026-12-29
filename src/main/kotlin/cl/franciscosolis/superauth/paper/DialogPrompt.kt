package cl.franciscosolis.superauth.paper

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.dialog.FormField
import cl.franciscosolis.simplecoreapi.paper.modules.dialog.DialogModule
import cl.franciscosolis.superauth.auth.AuthMethod
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import kotlin.time.Duration.Companion.seconds

/** A login takes passwords from when `password.max-length` allowed longer ones. */
fun passwordFieldLength(login: Boolean, max: Int): Int = if (login) maxOf(max, LONGEST_PASSWORD) else max

private const val LONGEST_PASSWORD = 256

/** The native dialog that registers or logs in. It cannot be dismissed, only answered or left. */
class DialogPrompt(private val auth: PaperAuth) {

    private val dialogs = requireModule<DialogModule>()

    /** Shows the dialog, with [error] as its text when the previous answer did not work. */
    fun open(player: Player, registered: Boolean, error: Component? = null) {
        if (auth.state.isAuthenticated(player.uniqueId)) return
        fun text(key: String) = auth.messages.get(key, player)
        val length = passwordFieldLength(registered, auth.settings.passwordLength.last)
        val title = text(if (registered) "dialog.login" else "dialog.register")
        val fields = buildList {
            add(FormField.Text("password", text("dialog.password"), maxLength = length))
            if (!registered) add(FormField.Text("confirmation", text("dialog.confirmation"), maxLength = length))
        }
        dialogs.form(
            auth.plugin,
            player,
            title,
            fields,
            body = error,
            submit = text("button.accept"),
            cancel = text("button.disconnect"),
            timeout = auth.settings.maxTime.coerceAtLeast(1.seconds),
            closeable = false,
            onCancel = { player.kick(text("kick.disconnected")) },
            onFailure = { open(player, registered, text("error.failed")) },
        ) { values ->
            val name = player.name
            val ip = player.ip
            val password = values.text("password")
            val confirmation = if (registered) password else values.text("confirmation")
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
